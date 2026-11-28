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
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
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

	public CertificationService(GroupAccess groupAccess, BetGroupRepository betGroupRepository,
			MembershipRepository membershipRepository, CertificationRepository certificationRepository,
			PhotoStorage photoStorage, TransactionTemplate transactionTemplate, Clock clock,
			ApplicationEventPublisher eventPublisher) {
		this.groupAccess = groupAccess;
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.photoStorage = photoStorage;
		this.transactionTemplate = transactionTemplate;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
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
		// 반려 버튼은 반려 기능(US6)을 만들 때 켠다. 그 전에는 누를 곳이 없으므로 false.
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
	 * 사진 읽기. 같은 그룹 구성원만 받을 수 있다(FR-010). 없는 인증 404, 구성원이 아니면 403.
	 * 반려된 사진을 올린 본인과 방장만 보게 하는 규칙은 반려 기능(US6)에서 더한다. 그 전에는 REJECTED 인증이 생기지 않는다.
	 */
	@Transactional(readOnly = true)
	public Photo photo(Long userId, Long certificationId) {
		Certification certification = certificationRepository.findById(certificationId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "인증을 찾을 수 없어요."));
		groupAccess.requireMember(userId, certification.getMembership().getGroup().getId());
		return new Photo(photoStorage.read(certification.getPhotoPath()), certification.getContentType());
	}

	/** 내려 줄 사진의 내용과 형식. */
	public record Photo(byte[] data, String contentType) {
	}

}
