package com.jaksim.board;

import java.time.Clock;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jaksim.board.dto.Rejection;
import com.jaksim.board.dto.Today;
import com.jaksim.board.dto.TodayEntry;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.certification.RejectionRule;
import com.jaksim.certification.dto.CertificationResponse;
import com.jaksim.common.GroupAccess;
import com.jaksim.config.ClockConfig;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.FineTotals;
import com.jaksim.group.BetGroup;
import com.jaksim.group.GroupPhase;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

/** 폰 화면의 today (FR-011, FR-014). */
@Service
public class TodayService {

	private final GroupAccess groupAccess;
	private final MembershipRepository membershipRepository;
	private final CertificationRepository certificationRepository;
	private final FineRepository fineRepository;
	private final Clock clock;

	public TodayService(GroupAccess groupAccess, MembershipRepository membershipRepository,
			CertificationRepository certificationRepository, FineRepository fineRepository, Clock clock) {
		this.groupAccess = groupAccess;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.fineRepository = fineRepository;
		this.clock = clock;
	}

	/** 구성원만 볼 수 있다(FR-010). 없는 그룹 404, 구성원이 아니면 403. */
	@Transactional(readOnly = true)
	public Today today(Long userId, Long groupId) {
		Membership me = groupAccess.requireMember(userId, groupId);
		BetGroup group = me.getGroup();
		LocalDate today = LocalDate.now(clock);
		GroupPhase phase = GroupPhase.of(group.getStartDate(), group.getEndDate(), today);

		Map<Long, Certification> approvedByMember = new HashMap<>();
		Set<Long> rejectedMembers = new HashSet<>();
		for (Certification c : certificationRepository.findByGroupIdAndCertDate(groupId, today)) {
			Long membershipId = c.getMembership().getId();
			if (c.getStatus() == CertificationStatus.APPROVED) {
				approvedByMember.put(membershipId, c);
			}
			else {
				rejectedMembers.add(membershipId);
			}
		}

		List<TodayEntry> members = membershipRepository.findMembersWithUser(groupId)
			.stream()
			.map(m -> entry(me, group, m, today, approvedByMember.get(m.getId()), rejectedMembers.contains(m.getId())))
			.toList();
		TodayEntry my = members.stream().filter(e -> e.membershipId().equals(me.getId())).findFirst().orElseThrow();
		boolean canUpload = phase == GroupPhase.ACTIVE && !approvedByMember.containsKey(me.getId());

		int myTotalFine = FineTotals.of(fineRepository.findByMembershipId(me.getId()), group.getFineCap()).totalFine();
		// 반려 안내(FR-030): 내 인증 가운데 반려된 것만, 반려된 시각이 최신인 순.
		List<Rejection> myRejections = certificationRepository
			.findByMembershipIdAndStatusOrderByRejectedAtDescIdDesc(me.getId(), CertificationStatus.REJECTED)
			.stream()
			.map(c -> new Rejection(c.getId(), c.getCertDate(),
					c.getRejectedAt().atZone(ClockConfig.ZONE).toOffsetDateTime()))
			.toList();
		return new Today(today, group.getGoal(), phase, canUpload, myTotalFine, my, members, myRejections);
	}

	private static TodayEntry entry(Membership viewer, BetGroup group, Membership member, LocalDate today,
			Certification approved, boolean rejected) {
		return new TodayEntry(member.getId(), member.getUser().getDisplayName(),
				status(group, member, today, approved != null, rejected),
				approved == null ? null
						: CertificationResponse.of(approved, RejectionRule.canReject(viewer, group, approved, today)));
	}

	private static DayStatus status(BetGroup group, Membership member, LocalDate today, boolean approved,
			boolean rejected) {
		// 종료일이 지나면 오늘은 그룹 기간의 칸이 아니다. (시작 전은 아래 계산의 "대상 아님"으로 나온다.)
		if (today.isAfter(group.getEndDate())) {
			return DayStatus.NOT_APPLICABLE;
		}
		LocalDate fineStartDate = DayStatusCalculator.fineStartDate(group.getStartDate(), member.getJoinedDate());
		// 승인된 면제는 면제 기능(US8)에서 넣는다. 그 전에는 항상 거짓.
		return DayStatusCalculator.calculate(today, today, fineStartDate, approved, false, rejected);
	}

}
