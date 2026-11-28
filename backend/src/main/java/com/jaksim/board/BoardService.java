package com.jaksim.board;

import java.time.Clock;
import java.time.LocalDate;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jaksim.board.RankingCalculator.Candidate;
import com.jaksim.board.dto.Board;
import com.jaksim.board.dto.BoardDay;
import com.jaksim.board.dto.BoardRow;
import com.jaksim.board.dto.FineSummary;
import com.jaksim.board.dto.LedgerEntry;
import com.jaksim.board.dto.RankingEntry;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.certification.RejectionRule;
import com.jaksim.config.ClockConfig;
import com.jaksim.exemption.Exemption;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.fine.Fine;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.FineTotals;
import com.jaksim.group.BetGroup;
import com.jaksim.group.GroupService;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.group.dto.GroupDetail;

/** PC 현황판(FR-016~FR-020). 저장하지 않고 조회할 때 모두 계산한다. */
@Service
public class BoardService {

	private final GroupService groupService;
	private final MembershipRepository membershipRepository;
	private final CertificationRepository certificationRepository;
	private final FineRepository fineRepository;
	private final ExemptionRepository exemptionRepository;
	private final Clock clock;

	public BoardService(GroupService groupService, MembershipRepository membershipRepository,
			CertificationRepository certificationRepository, FineRepository fineRepository,
			ExemptionRepository exemptionRepository, Clock clock) {
		this.groupService = groupService;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.fineRepository = fineRepository;
		this.exemptionRepository = exemptionRepository;
		this.clock = clock;
	}

	/** 구성원만 볼 수 있다(FR-010). 없는 그룹 404, 구성원이 아니면 403(GroupService.detail이 검사한다). */
	@Transactional(readOnly = true)
	public Board board(Long userId, Long groupId) {
		GroupDetail detail = groupService.detail(userId, groupId);
		LocalDate today = LocalDate.now(clock);
		List<Membership> members = membershipRepository.findMembersWithUser(groupId);
		BetGroup group = members.getFirst().getGroup();
		Membership viewer = members.stream().filter(m -> m.getUser().getId().equals(userId)).findFirst().orElseThrow();
		List<LocalDate> dates = group.getStartDate().datesUntil(group.getEndDate().plusDays(1)).toList();

		// 구성원별: 날짜 → 인정된 인증, 날짜 → 반려된 인증(올린 순으로 덮어써 그날 마지막으로 올린 것).
		Map<Long, Map<LocalDate, Certification>> approved = new HashMap<>();
		Map<Long, Map<LocalDate, Certification>> rejected = new HashMap<>();
		for (Certification c : certificationRepository.findByGroupId(groupId)) {
			Long membershipId = c.getMembership().getId();
			Map<Long, Map<LocalDate, Certification>> target = c.getStatus() == CertificationStatus.APPROVED ? approved
					: rejected;
			target.computeIfAbsent(membershipId, k -> new HashMap<>()).put(c.getCertDate(), c);
		}

		// 구성원별: 승인된 면제가 있는 날짜.
		Map<Long, Set<LocalDate>> exempted = new HashMap<>();
		for (Exemption e : exemptionRepository.findByGroupIdAndStatus(groupId, ExemptionStatus.APPROVED)) {
			exempted.computeIfAbsent(e.getMembership().getId(), k -> new HashSet<>()).add(e.getExemptDate());
		}

		List<Fine> groupFines = fineRepository.findByGroupIdNewestFirst(groupId);
		Map<Long, List<Fine>> finesByMember = new HashMap<>();
		for (Fine f : groupFines) {
			finesByMember.computeIfAbsent(f.getMembership().getId(), k -> new ArrayList<>()).add(f);
		}

		List<BoardRow> rows = new ArrayList<>();
		List<FineSummary> fines = new ArrayList<>();
		List<FineTotals> totals = new ArrayList<>();
		List<Candidate> candidates = new ArrayList<>();
		for (Membership m : members) {
			Map<LocalDate, Certification> myApproved = approved.getOrDefault(m.getId(), Map.of());
			Map<LocalDate, Certification> myRejected = rejected.getOrDefault(m.getId(), Map.of());
			String name = m.getUser().getDisplayName();
			rows.add(new BoardRow(m.getId(), name, m.getRole(),
					days(viewer, group, m, today, dates, myApproved, myRejected,
							exempted.getOrDefault(m.getId(), Set.of()))));

			FineTotals total = FineTotals.of(finesByMember.getOrDefault(m.getId(), List.of()), group.getFineCap());
			totals.add(total);
			fines.add(new FineSummary(m.getId(), name, total.totalFine(), total.rawFine(), total.capReached()));
			candidates.add(new Candidate(m.getId(), name, myApproved.size(), total.totalFine(), m.getJoinedAt()));
		}

		List<RankingEntry> ranking = RankingCalculator.rank(candidates)
			.stream()
			.map(r -> new RankingEntry(r.rank(), r.candidate().membershipId(), r.candidate().displayName(),
					r.candidate().certifiedDays(), r.candidate().totalFine()))
			.toList();
		List<LedgerEntry> ledger = groupFines.stream()
			.map(f -> new LedgerEntry(f.getId(), f.getFineDate(), f.getMembership().getId(),
					f.getMembership().getUser().getDisplayName(), f.getAmount(), f.getReason(), f.isCancelled()))
			.toList();
		return new Board(detail, today, dates, rows, ranking, fines, FineTotals.fund(totals), ledger);
	}

	/**
	 * 한 사람 줄의 칸들. 인증 id는 CERTIFIED 칸에 담고, 방장에게는 REJECTED 칸에도 담는다(반려한 사진을 다시 보도록).
	 * uploadedAt은 인증 id가 가리키는 인증을 올린 시각이고, 인증 id가 없으면 null이다.
	 * canReject는 인정된 인증이 있는 칸에서 RejectionRule로 계산한다(Certification.canReject와 같은 규칙).
	 */
	private static List<BoardDay> days(Membership viewer, BetGroup group, Membership member, LocalDate today,
			List<LocalDate> dates, Map<LocalDate, Certification> approved, Map<LocalDate, Certification> rejected,
			Set<LocalDate> exempted) {
		LocalDate fineStartDate = DayStatusCalculator.fineStartDate(group.getStartDate(), member.getJoinedDate());
		boolean viewerIsOwner = viewer.getRole() == MemberRole.OWNER;
		return dates.stream().map(date -> {
			DayStatus status = DayStatusCalculator.calculate(date, today, fineStartDate, approved.containsKey(date),
					exempted.contains(date), rejected.containsKey(date));
			Certification shown = null;
			boolean canReject = false;
			if (status == DayStatus.CERTIFIED) {
				shown = approved.get(date);
				canReject = RejectionRule.canReject(viewer, group, member.getId(), CertificationStatus.APPROVED, today);
			}
			else if (status == DayStatus.REJECTED && viewerIsOwner) {
				shown = rejected.get(date);
			}
			if (shown == null) {
				return new BoardDay(date, status, null, null, canReject);
			}
			return new BoardDay(date, status, shown.getId(),
					shown.getUploadedAt().atZone(ClockConfig.ZONE).toOffsetDateTime(), canReject);
		}).toList();
	}

}
