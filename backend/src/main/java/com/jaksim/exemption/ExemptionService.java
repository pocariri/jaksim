package com.jaksim.exemption;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.common.GroupAccess;
import com.jaksim.exemption.dto.CreateExemptionRequest;
import com.jaksim.exemption.dto.ExemptionResponse;
import com.jaksim.fine.FineReconciler;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.realtime.GroupChangedEvent;

/**
 * 사정 면제(US8, FR-034~FR-036, contracts/api.md "사정 면제").
 * 신청·승인·거절은 data-model.md "잠금 규칙"의 순서를 지킨다: (트랜잭션) 그룹 행 잠금 → 시계를 읽어 오늘을 정함 →
 * 검사와 변경 → 커밋 → changed 알림. 실패하면 아무것도 바꾸지 않고 알림도 보내지 않는다.
 * 승인하면(방장 본인의 신청 포함) FineReconciler로 그날 벌금을 맞춘다. 이미 붙은 벌금은 취소된다.
 */
@Service
public class ExemptionService {

	private static final List<ExemptionStatus> ACTIVE = List.of(ExemptionStatus.PENDING, ExemptionStatus.APPROVED);

	private final GroupAccess groupAccess;
	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;
	private final CertificationRepository certificationRepository;
	private final ExemptionRepository exemptionRepository;
	private final FineReconciler fineReconciler;
	private final TransactionTemplate transactionTemplate;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;

	public ExemptionService(GroupAccess groupAccess, BetGroupRepository betGroupRepository,
			MembershipRepository membershipRepository, CertificationRepository certificationRepository,
			ExemptionRepository exemptionRepository, FineReconciler fineReconciler,
			TransactionTemplate transactionTemplate, Clock clock, ApplicationEventPublisher eventPublisher) {
		this.groupAccess = groupAccess;
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.exemptionRepository = exemptionRepository;
		this.fineReconciler = fineReconciler;
		this.transactionTemplate = transactionTemplate;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
	}

	/** 목록: 방장은 그룹의 모든 신청, 구성원은 자기 신청만. 최근에 낸 순. 없는 그룹 404, 구성원이 아니면 403. */
	@Transactional(readOnly = true)
	public List<ExemptionResponse> list(Long userId, Long groupId) {
		Membership me = groupAccess.requireMember(userId, groupId);
		BetGroup group = me.getGroup();
		LocalDate today = LocalDate.now(clock);
		List<Exemption> exemptions = me.getRole() == MemberRole.OWNER
				? exemptionRepository.findByGroupIdNewestFirst(groupId)
				: exemptionRepository.findByMembershipIdNewestFirst(me.getId());
		return exemptions.stream().map(e -> ExemptionResponse.of(e, group, today)).toList();
	}

	/**
	 * 신청(FR-034). 오늘이 그룹 기간(시작일~종료일)이 아니면 409 OUT_OF_PERIOD, 지난 날짜 400 INVALID_INPUT,
	 * 종료일보다 뒤 409 OUT_OF_PERIOD, 같은 날 대기·승인 신청이 있으면 409 ALREADY_REQUESTED,
	 * 그날 인정된 인증이 있으면 409 ALREADY_CERTIFIED. 방장 본인의 신청은 바로 승인한다(FR-035).
	 */
	public ExemptionResponse apply(Long userId, Long groupId, CreateExemptionRequest request) {
		Membership me = groupAccess.requireMember(userId, groupId);
		return transactionTemplate.execute(status -> applyLocked(groupId, me.getId(), request));
	}

	private ExemptionResponse applyLocked(Long groupId, Long membershipId, CreateExemptionRequest request) {
		BetGroup group = lockGroup(groupId);
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		LocalDate date = request.date();

		if (today.isBefore(group.getStartDate()) || today.isAfter(group.getEndDate())) {
			throw new ApiException(ErrorCode.OUT_OF_PERIOD, "그룹 기간이 아니라 면제를 신청할 수 없어요.");
		}
		if (date.isBefore(today)) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "지난 날짜는 면제를 신청할 수 없어요.");
		}
		if (date.isAfter(group.getEndDate())) {
			throw new ApiException(ErrorCode.OUT_OF_PERIOD, "그룹 기간 안의 날짜만 면제를 신청할 수 있어요.");
		}
		if (exemptionRepository.existsByMembershipIdAndExemptDateAndStatusIn(membershipId, date, ACTIVE)) {
			throw new ApiException(ErrorCode.ALREADY_REQUESTED);
		}
		if (certificationRepository.existsByMembershipIdAndCertDateAndStatus(membershipId, date,
				CertificationStatus.APPROVED)) {
			throw new ApiException(ErrorCode.ALREADY_CERTIFIED, "이미 인증한 날은 면제를 신청할 수 없어요.");
		}

		Membership member = membershipRepository.findById(membershipId).orElseThrow();
		Exemption exemption = exemptionRepository.save(new Exemption(member, date, request.reason().strip(), now));
		if (member.getRole() == MemberRole.OWNER) {
			exemption.approve(now);
			fineReconciler.reconcile(member, date, true);
		}
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		return ExemptionResponse.of(exemption, group, today);
	}

	/** 승인(FR-035, FR-036). 그날 벌금이 이미 있으면 취소한다. */
	public ExemptionResponse approve(Long userId, Long exemptionId) {
		return decide(userId, exemptionId, true);
	}

	/** 거절(FR-035). */
	public ExemptionResponse reject(Long userId, Long exemptionId) {
		return decide(userId, exemptionId, false);
	}

	/**
	 * 없는 신청 404, 구성원이 아니거나 방장이 아니면 403, 처리 기간(시작일 ~ 종료 다음 날 끝)이 지남 409 OUT_OF_PERIOD,
	 * 이미 처리됨 409 ALREADY_DECIDED.
	 */
	private ExemptionResponse decide(Long userId, Long exemptionId, boolean approve) {
		Long groupId = exemptionRepository.findGroupIdById(exemptionId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "면제 신청을 찾을 수 없어요."));
		Membership viewer = groupAccess.requireMember(userId, groupId);
		return transactionTemplate.execute(status -> decideLocked(groupId, viewer, exemptionId, approve));
	}

	private ExemptionResponse decideLocked(Long groupId, Membership viewer, Long exemptionId, boolean approve) {
		BetGroup group = lockGroup(groupId);
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();

		if (viewer.getRole() != MemberRole.OWNER) {
			throw new ApiException(ErrorCode.FORBIDDEN, "방장만 면제를 승인하거나 거절할 수 있어요.");
		}
		Exemption exemption = exemptionRepository.findById(exemptionId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "면제 신청을 찾을 수 없어요."));
		if (today.isBefore(group.getStartDate()) || today.isAfter(group.getEndDate().plusDays(1))) {
			throw new ApiException(ErrorCode.OUT_OF_PERIOD, "면제를 처리할 수 있는 기간이 지났어요.");
		}
		if (exemption.getStatus() != ExemptionStatus.PENDING) {
			throw new ApiException(ErrorCode.ALREADY_DECIDED);
		}

		if (approve) {
			exemption.approve(now);
			fineReconciler.reconcile(exemption.getMembership(), exemption.getExemptDate(), true);
		}
		else {
			exemption.reject(now);
		}
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		return ExemptionResponse.of(exemption, group, today);
	}

	private BetGroup lockGroup(Long groupId) {
		return betGroupRepository.findByIdForUpdate(groupId)
			.orElseThrow(() -> new ApiException(ErrorCode.NOT_FOUND, "그룹을 찾을 수 없어요."));
	}

}
