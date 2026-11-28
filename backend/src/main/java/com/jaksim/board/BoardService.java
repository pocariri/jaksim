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
import com.jaksim.fine.Fine;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.FineTotals;
import com.jaksim.group.BetGroup;
import com.jaksim.group.GroupService;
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
	private final Clock clock;

	public BoardService(GroupService groupService, MembershipRepository membershipRepository,
			CertificationRepository certificationRepository, FineRepository fineRepository, Clock clock) {
		this.groupService = groupService;
		this.membershipRepository = membershipRepository;
		this.certificationRepository = certificationRepository;
		this.fineRepository = fineRepository;
		this.clock = clock;
	}

	/** 구성원만 볼 수 있다(FR-010). 없는 그룹 404, 구성원이 아니면 403(GroupService.detail이 검사한다). */
	@Transactional(readOnly = true)
	public Board board(Long userId, Long groupId) {
		GroupDetail detail = groupService.detail(userId, groupId);
		LocalDate today = LocalDate.now(clock);
		List<Membership> members = membershipRepository.findMembersWithUser(groupId);
		BetGroup group = members.getFirst().getGroup();
		List<LocalDate> dates = group.getStartDate().datesUntil(group.getEndDate().plusDays(1)).toList();

		// 구성원별: 날짜 → 인정된 인증 id, 반려된 인증이 있는 날짜.
		Map<Long, Map<LocalDate, Long>> approved = new HashMap<>();
		Map<Long, Set<LocalDate>> rejected = new HashMap<>();
		for (Certification c : certificationRepository.findByGroupId(groupId)) {
			Long membershipId = c.getMembership().getId();
			if (c.getStatus() == CertificationStatus.APPROVED) {
				approved.computeIfAbsent(membershipId, k -> new HashMap<>()).put(c.getCertDate(), c.getId());
			}
			else {
				rejected.computeIfAbsent(membershipId, k -> new HashSet<>()).add(c.getCertDate());
			}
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
			Map<LocalDate, Long> myApproved = approved.getOrDefault(m.getId(), Map.of());
			Set<LocalDate> myRejected = rejected.getOrDefault(m.getId(), Set.of());
			String name = m.getUser().getDisplayName();
			rows.add(new BoardRow(m.getId(), name, m.getRole(), days(group, m, today, dates, myApproved, myRejected)));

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

	private static List<BoardDay> days(BetGroup group, Membership member, LocalDate today, List<LocalDate> dates,
			Map<LocalDate, Long> approved, Set<LocalDate> rejected) {
		LocalDate fineStartDate = DayStatusCalculator.fineStartDate(group.getStartDate(), member.getJoinedDate());
		return dates.stream().map(date -> {
			// 승인된 면제는 면제 기능(US8)에서 넣는다. 그 전에는 항상 거짓.
			DayStatus status = DayStatusCalculator.calculate(date, today, fineStartDate, approved.containsKey(date),
					false, rejected.contains(date));
			// 인증 id는 CERTIFIED 칸에만 담는다. 방장에게 REJECTED 칸의 id도 주는 규칙은 반려 기능(US6)에서 더한다.
			Long certificationId = status == DayStatus.CERTIFIED ? approved.get(date) : null;
			return new BoardDay(date, status, certificationId);
		}).toList();
	}

}
