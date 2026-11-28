package com.jaksim.fine;

import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Optional;

import org.springframework.stereotype.Component;

import com.jaksim.board.DayStatusCalculator;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.group.BetGroup;
import com.jaksim.group.Membership;

/**
 * 벌금 맞추기(data-model.md "벌금 맞추기 (reconcile)"). 한 구성원의 한 날짜에 대해 벌금 기록을 규칙에 맞춘다.
 * 벌금 규칙은 모두 여기 한 곳에 있다. 정산, 인증 반려(US6), 면제 승인(US8)이 이것을 부른다.
 * 부르는 쪽은 트랜잭션 안에서 그룹 행을 먼저 잠근 뒤 부른다(data-model.md "잠금 규칙").
 */
@Component
public class FineReconciler {

	private final FineRepository fineRepository;
	private final CertificationRepository certificationRepository;
	private final Clock clock;

	public FineReconciler(FineRepository fineRepository, CertificationRepository certificationRepository,
			Clock clock) {
		this.fineRepository = fineRepository;
		this.certificationRepository = certificationRepository;
		this.clock = clock;
	}

	/**
	 * @param approvedExemption 그날 승인된 면제가 있는가. 부르는 쪽이 ExemptionRepository로 조회해 넘긴다
	 */
	public Outcome reconcile(Membership member, LocalDate date, boolean approvedExemption) {
		BetGroup group = member.getGroup();
		boolean approvedCertification = certificationRepository.existsByMembershipIdAndCertDateAndStatus(
				member.getId(), date, CertificationStatus.APPROVED);
		boolean required = fineRequired(date,
				DayStatusCalculator.fineStartDate(group.getStartDate(), member.getJoinedDate()),
				group.getLastSettledDate(), approvedCertification, approvedExemption);
		Optional<Fine> existing = fineRepository.findByMembershipIdAndFineDate(member.getId(), date);

		if (required && existing.isEmpty()) {
			boolean rejected = certificationRepository.existsByMembershipIdAndCertDateAndStatus(member.getId(), date,
					CertificationStatus.REJECTED);
			fineRepository.save(new Fine(member, date, group.getDailyFine(),
					rejected ? FineReason.REJECTED : FineReason.MISSED, LocalDateTime.now(clock)));
			return Outcome.CREATED;
		}
		if (!required && existing.isPresent() && !existing.get().isCancelled()) {
			existing.get().cancel(LocalDateTime.now(clock));
			return Outcome.CANCELLED;
		}
		return Outcome.UNCHANGED;
	}

	/**
	 * 벌금이 있어야 하는가: 날짜가 벌금 대상 시작일 이상이고, 정산이 끝난 날(last_settled_date 이하)이며,
	 * 인정된 인증도 승인된 면제도 없다. last_settled_date가 비어 있으면 정산이 끝난 날이 없다.
	 */
	static boolean fineRequired(LocalDate date, LocalDate fineStartDate, LocalDate lastSettledDate,
			boolean approvedCertification, boolean approvedExemption) {
		return !date.isBefore(fineStartDate) && lastSettledDate != null && !date.isAfter(lastSettledDate)
				&& !approvedCertification && !approvedExemption;
	}

	public enum Outcome {
		CREATED, CANCELLED, UNCHANGED
	}

}
