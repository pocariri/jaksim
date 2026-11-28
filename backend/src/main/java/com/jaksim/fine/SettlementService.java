package com.jaksim.fine;

import java.time.Clock;
import java.time.LocalDate;
import java.util.List;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.fine.FineReconciler.Outcome;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.realtime.GroupChangedEvent;

/**
 * 벌금 정산(FR-021~FR-023, data-model.md "정산 대상 날짜", "잠금 규칙").
 * <ul>
 * <li>그룹마다 max(start_date, last_settled_date + 1) ~ min(정산할 날짜, 어제, end_date)를 정산한다.</li>
 * <li>오늘과 앞으로의 날짜는 절대 정산하지 않는다.</li>
 * <li>그룹을 phase로 거르지 않는다. 종료일의 벌금은 종료 다음 날 정산에서 붙는다.</li>
 * <li>그룹 하나당 트랜잭션 하나. 한 그룹의 실패가 다른 그룹을 막지 않는다.</li>
 * <li>벌금 규칙은 FineReconciler 한 곳에 있다. 여러 번 실행해도 결과가 같다.</li>
 * <li>살펴본 그룹마다 커밋 뒤 changed를 보낸다. 새 벌금이 0건이어도, 정산할 날짜가 없어도 보낸다(날짜가 바뀌었으므로
 * 열려 있는 화면이 어제의 "인증 완료"나 "시작 전"에 머물지 않게, contracts/api.md).</li>
 * </ul>
 */
@Service
public class SettlementService {

	private static final Logger log = LoggerFactory.getLogger(SettlementService.class);

	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;
	private final FineReconciler fineReconciler;
	private final ExemptionRepository exemptionRepository;
	private final TransactionTemplate transactionTemplate;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;

	public SettlementService(BetGroupRepository betGroupRepository, MembershipRepository membershipRepository,
			FineReconciler fineReconciler, ExemptionRepository exemptionRepository,
			TransactionTemplate transactionTemplate, Clock clock, ApplicationEventPublisher eventPublisher) {
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.fineReconciler = fineReconciler;
		this.exemptionRepository = exemptionRepository;
		this.transactionTemplate = transactionTemplate;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
	}

	/** 자정 예약 실행과 서버 시작 때 실행: 모든 그룹을 어제까지 정산한다. */
	public SettlementResult settleThroughYesterday() {
		return settleAll(LocalDate.now(clock).minusDays(1));
	}

	/** 운영자 정산(FR-038): 모든 그룹을 지정한 날짜까지 정산한다. 오늘이나 앞날이면 400 SETTLE_DATE_NOT_PAST. */
	public SettlementResult settleThrough(LocalDate date) {
		if (!date.isBefore(LocalDate.now(clock))) {
			throw new ApiException(ErrorCode.SETTLE_DATE_NOT_PAST);
		}
		return settleAll(date);
	}

	/**
	 * 그룹 하나를 지정한 날짜까지 정산한다(어제를 넘지 않는다). 이미 트랜잭션이 있으면 그 안에서 한다.
	 * 시연 데이터(DemoSeedService)가 부른다.
	 */
	@Transactional
	public GroupSettlement settleGroup(Long groupId, LocalDate through) {
		return settleLocked(groupId, through);
	}

	private SettlementResult settleAll(LocalDate through) {
		int groups = 0;
		int created = 0;
		int cancelled = 0;
		for (Long groupId : betGroupRepository.findAllIds()) {
			try {
				GroupSettlement result = transactionTemplate.execute(status -> settleLocked(groupId, through));
				if (result != null && result.settled()) {
					groups++;
					created += result.finesCreated();
					cancelled += result.finesCancelled();
				}
			}
			catch (RuntimeException e) {
				log.error("그룹 {}의 정산에 실패했다. 다른 그룹은 계속 정산한다", groupId, e);
			}
		}
		return new SettlementResult(through, groups, created, cancelled);
	}

	/** 잠금 규칙: ① 그룹 행 잠금 → ② 시계를 읽어 오늘을 정함 → ③ 맞추기 → (커밋은 부른 쪽) → ⑤ 커밋 뒤 changed. */
	private GroupSettlement settleLocked(Long groupId, LocalDate through) {
		BetGroup group = betGroupRepository.findByIdForUpdate(groupId).orElse(null);
		if (group == null) {
			return GroupSettlement.NOTHING;
		}
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		LocalDate yesterday = LocalDate.now(clock).minusDays(1);
		LocalDate to = earliest(earliest(through, yesterday), group.getEndDate());
		LocalDate from = group.getLastSettledDate() == null ? group.getStartDate()
				: latest(group.getStartDate(), group.getLastSettledDate().plusDays(1));
		if (from.isAfter(to)) {
			return GroupSettlement.NOTHING;
		}

		group.markSettledThrough(to);
		List<Membership> members = membershipRepository.findMembersWithUser(groupId);
		int created = 0;
		int cancelled = 0;
		for (LocalDate date = from; !date.isAfter(to); date = date.plusDays(1)) {
			for (Membership member : members) {
				boolean approvedExemption = exemptionRepository.existsByMembershipIdAndExemptDateAndStatus(member.getId(),
						date, ExemptionStatus.APPROVED);
				Outcome outcome = fineReconciler.reconcile(member, date, approvedExemption);
				if (outcome == Outcome.CREATED) {
					created++;
				}
				else if (outcome == Outcome.CANCELLED) {
					cancelled++;
				}
			}
		}
		return new GroupSettlement(true, created, cancelled);
	}

	private static LocalDate earliest(LocalDate a, LocalDate b) {
		return a.isBefore(b) ? a : b;
	}

	private static LocalDate latest(LocalDate a, LocalDate b) {
		return a.isAfter(b) ? a : b;
	}

	/** 그룹 하나의 정산 결과. settled는 이번에 정산할 날짜가 있었는가. */
	public record GroupSettlement(boolean settled, int finesCreated, int finesCancelled) {

		static final GroupSettlement NOTHING = new GroupSettlement(false, 0, 0);

	}

}
