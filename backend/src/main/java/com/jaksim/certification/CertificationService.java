package com.jaksim.certification;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;
import org.springframework.web.multipart.MultipartFile;

import com.jaksim.certification.dto.CertificationResponse;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.common.GroupAccess;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.fine.FineReconciler;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.realtime.GroupChangedEvent;

@Service
public class CertificationService {

	private static final Logger log = LoggerFactory.getLogger(CertificationService.class);

	private final GroupAccess groupAccess;
	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;
	private final CertificationRepository certificationRepository;
	private final PhotoStorage photoStorage;
	private final TransactionTemplate transactionTemplate;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;
	private final FineReconciler fineReconciler;
	private final ExemptionRepository exemptionRepository;

	public CertificationService(GroupAccess groupAccess, BetGroupRepository betGroupRepository,
			MembershipRepository membershipRepository, CertificationRepository certificationRepository,
			PhotoStorage photoStorage, TransactionTemplate transactionTemplate, Clock clock,
			ApplicationEventPublisher eventPublisher, FineReconciler fineReconciler,
			ExemptionRepository exemptionRepository) {
		this.groupAccess = groupAccess;
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.photoStorage = photoStorage;
		this.transactionTemplate = transactionTemplate;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
		this.fineReconciler = fineReconciler;
		this.exemptionRepository = exemptionRepository;
	}

	/**
	 * 인증 올리기(FR-012, FR-013). data-model.md "잠금 규칙"의 순서를 지킨다:
	 * 사진 파일 저장 → (트랜잭션) 그룹 행 잠금 → 시계를 읽어 오늘을 정함 → 기간·중복 검사 → 저장 → 커밋 → changed 알림.
	 * 트랜잭션이 실패하면(커밋 실패 포함) 저장한 파일을 지운다.
	 * 이 메서드에는 @Transactional을 달지 않는다. 커밋까지 끝난 뒤에 실패 여부를 알아야 파일을 지울 수 있기 때문이다.
	 */
	public CertificationResponse upload(Long userId, Long groupId, MultipartFile photo) {
		// 디스크에 쓰기 전에 없는 그룹(404)과 구성원이 아닌 사람(403)을 거른다.
		Membership me = groupAccess.requireMember(userId, groupId);

		StoredPhoto stored;
		try (InputStream in = photo.getInputStream()) {
			stored = photoStorage.save(in);
		}
		catch (IOException e) {
			throw new UncheckedIOException("올린 사진을 읽지 못했어요.", e);
		}

		try {
			return transactionTemplate.execute(status -> saveCertification(groupId, me.getId(), stored));
		}
		catch (RuntimeException e) {
			deleteQuietly(stored);
			throw e;
		}
	}

	private CertificationResponse saveCertification(Long groupId, Long membershipId, StoredPhoto stored) {
		BetGroup group = betGroupRepository.findByIdForUpdate(groupId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "그룹을 찾을 수 없어요."));
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();

		if (today.isBefore(group.getStartDate()) || today.isAfter(group.getEndDate())) {
			throw new ApiException(ErrorCode.OUT_OF_PERIOD);
		}
		if (certificationRepository.existsByMembershipIdAndCertDateAndStatus(membershipId, today,
				CertificationStatus.APPROVED)) {
			throw new ApiException(ErrorCode.ALREADY_CERTIFIED);
		}
		Certification certification = certificationRepository.save(new Certification(
				membershipRepository.getReferenceById(membershipId), today, stored.fileName(), stored.contentType(), now));
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		// 올린 사람 본인은 자기 인증을 반려할 수 없으므로(RejectionRule) 응답의 canReject는 항상 false다.
		return CertificationResponse.of(certification, false);
	}

	private void deleteQuietly(StoredPhoto stored) {
		try {
			photoStorage.delete(stored.fileName());
		}
		catch (RuntimeException e) {
			log.warn("인증이 실패해 사진 파일을 지우려 했으나 지우지 못했다: {}", stored.fileName(), e);
		}
	}

	/**
	 * 인증 반려(US6, FR-028~FR-031). data-model.md "잠금 규칙"의 순서를 지킨다:
	 * (트랜잭션) 그룹 행 잠금 → 시계를 읽어 오늘을 정함 → 권한·기간 검사 → status와 rejected_at 변경 → 벌금 맞추기 → 커밋 →
	 * changed 알림. 인증 행은 그룹 행을 잠근 뒤에 읽어, 동시에 들어온 반려·정산과 겹쳐도 최신 상태로 검사한다.
	 * 없는 인증 404, 구성원이 아니거나 방장이 아니면 403, 방장 본인 인증 409 CANNOT_REJECT_OWN,
	 * 반려 기간(시작일 ~ 종료 다음 날)이 지남 409 OUT_OF_PERIOD, 이미 반려됨 409 ALREADY_REJECTED.
	 * 실패하면 아무것도 바꾸지 않고 알림도 보내지 않는다.
	 */
	public CertificationResponse reject(Long userId, Long certificationId) {
		Long groupId = certificationRepository.findGroupIdById(certificationId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "인증을 찾을 수 없어요."));
		Membership viewer = groupAccess.requireMember(userId, groupId);
		return transactionTemplate.execute(status -> rejectLocked(groupId, viewer, certificationId));
	}

	private CertificationResponse rejectLocked(Long groupId, Membership viewer, Long certificationId) {
		BetGroup group = betGroupRepository.findByIdForUpdate(groupId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "그룹을 찾을 수 없어요."));
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();

		if (viewer.getRole() != MemberRole.OWNER) {
			throw new ApiException(ErrorCode.FORBIDDEN, "방장만 반려할 수 있어요.");
		}
		Certification certification = certificationRepository.findById(certificationId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "인증을 찾을 수 없어요."));
		if (certification.getMembership().getId().equals(viewer.getId())) {
			throw new ApiException(ErrorCode.CANNOT_REJECT_OWN);
		}
		if (!RejectionRule.withinPeriod(group, today)) {
			throw new ApiException(ErrorCode.OUT_OF_PERIOD, "반려할 수 있는 기간이 지났어요.");
		}
		if (certification.getStatus() == CertificationStatus.REJECTED) {
			throw new ApiException(ErrorCode.ALREADY_REJECTED);
		}

		certification.reject(now);
		// 정산이 끝난 날이면 사유 REJECTED 벌금이 바로 생긴다. 오늘이나 아직 정산 전인 날은 정산 때 생긴다.
		// 그날 면제가 승인돼 있으면 벌금을 만들지 않는다(FR-029, US6 시나리오 8).
		boolean approvedExemption = exemptionRepository.existsByMembershipIdAndExemptDateAndStatus(
				certification.getMembership().getId(), certification.getCertDate(), ExemptionStatus.APPROVED);
		fineReconciler.reconcile(certification.getMembership(), certification.getCertDate(), approvedExemption);
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		return CertificationResponse.of(certification, RejectionRule.canReject(viewer, group, certification, today));
	}

	/**
	 * 사진 읽기. 같은 그룹 구성원만 받을 수 있다(FR-010). 없는 인증 404, 구성원이 아니면 403.
	 * 반려된 사진은 올린 본인과 방장만 볼 수 있다(다른 구성원은 403).
	 */
	@Transactional(readOnly = true)
	public Photo photo(Long userId, Long certificationId) {
		Certification certification = certificationRepository.findById(certificationId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "인증을 찾을 수 없어요."));
		Membership viewer = groupAccess.requireMember(userId, certification.getMembership().getGroup().getId());
		if (!RejectionRule.canViewPhoto(viewer, certification)) {
			throw new ApiException(ErrorCode.FORBIDDEN, "반려된 사진은 올린 사람과 방장만 볼 수 있어요.");
		}
		return new Photo(photoStorage.read(certification.getPhotoPath()), certification.getContentType());
	}

	/** 내려 줄 사진의 내용과 형식. */
	public record Photo(byte[] data, String contentType) {
	}

}
