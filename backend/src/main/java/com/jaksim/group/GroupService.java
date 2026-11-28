package com.jaksim.group;

import java.security.SecureRandom;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.stream.Collectors;

import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.common.GroupAccess;
import com.jaksim.group.dto.CreateGroupRequest;
import com.jaksim.group.dto.GroupDetail;
import com.jaksim.group.dto.GroupSummary;
import com.jaksim.group.dto.Member;
import com.jaksim.realtime.GroupChangedEvent;

@Service
public class GroupService {

	static final int MAX_MEMBERS = 20;
	private static final String INVITE_CODE_CHARS = "ABCDEFGHIJKLMNOPQRSTUVWXYZ0123456789";
	private static final int INVITE_CODE_LENGTH = 8;

	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;
	private final UserRepository userRepository;
	private final GroupAccess groupAccess;
	private final Clock clock;
	private final ApplicationEventPublisher eventPublisher;
	private final SecureRandom random = new SecureRandom();

	public GroupService(BetGroupRepository betGroupRepository, MembershipRepository membershipRepository,
			UserRepository userRepository, GroupAccess groupAccess, Clock clock,
			ApplicationEventPublisher eventPublisher) {
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
		this.userRepository = userRepository;
		this.groupAccess = groupAccess;
		this.clock = clock;
		this.eventPublisher = eventPublisher;
	}

	/** 그룹 만들기(FR-005, FR-006, FR-007). 만든 사람이 방장이 된다. */
	@Transactional
	public GroupDetail create(Long userId, CreateGroupRequest request) {
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();
		if (request.startDate().isBefore(today)) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "시작일은 오늘이거나 그 뒤여야 해요.");
		}
		if (request.endDate().isBefore(request.startDate())) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "종료일은 시작일과 같거나 그 뒤여야 해요.");
		}
		if (request.fineCap() != null && request.fineCap() < request.dailyFine()) {
			throw new ApiException(ErrorCode.INVALID_INPUT, "벌금 상한은 하루 벌금 이상이어야 해요.");
		}

		User owner = userRepository.getReferenceById(userId);
		BetGroup group = betGroupRepository.save(new BetGroup(request.goal(), request.startDate(), request.endDate(),
				request.dailyFine(), request.fineCap(), newInviteCode(), owner, now));
		Membership membership = membershipRepository.save(new Membership(group, owner, MemberRole.OWNER, now, today));
		return detail(group, membership, today);
	}

	/**
	 * 초대 코드로 참여(FR-008). data-model.md "잠금 규칙"대로 그룹 행을 먼저 잠그고, 그 뒤에 시계를 읽어 검사한다.
	 * 이미 구성원이면 그대로 돌려준다(바뀐 것이 없으므로 알리지 않는다). 새로 참여하면 커밋 뒤 그 그룹에 changed를 보낸다.
	 * 받은 코드는 앞뒤 공백을 없애고 대문자로 바꾼 뒤 찾는다.
	 */
	@Transactional
	public GroupDetail join(Long userId, String inviteCode) {
		String normalizedCode = inviteCode.strip().toUpperCase(Locale.ROOT);
		Long groupId = betGroupRepository.findByInviteCode(normalizedCode)
			.map(BetGroup::getId)
			.orElseThrow(() -> new ApiException(ErrorCode.INVITE_CODE_NOT_FOUND));
		BetGroup group = betGroupRepository.findByIdForUpdate(groupId)
			.orElseThrow(() -> new ApiException(ErrorCode.INVITE_CODE_NOT_FOUND));
		LocalDateTime now = LocalDateTime.now(clock);
		LocalDate today = now.toLocalDate();

		var existing = membershipRepository.findByGroupIdAndUserId(groupId, userId);
		if (existing.isPresent()) {
			return detail(group, existing.get(), today);
		}
		if (today.isAfter(group.getEndDate())) {
			throw new ApiException(ErrorCode.GROUP_ENDED);
		}
		if (membershipRepository.countByGroupId(groupId) >= MAX_MEMBERS) {
			throw new ApiException(ErrorCode.GROUP_FULL);
		}
		Membership membership = membershipRepository
			.save(new Membership(group, userRepository.getReferenceById(userId), MemberRole.MEMBER, now, today));
		eventPublisher.publishEvent(new GroupChangedEvent(groupId));
		return detail(group, membership, today);
	}

	/** 내가 속한 그룹 목록(FR-009). */
	@Transactional(readOnly = true)
	public List<GroupSummary> myGroups(Long userId) {
		LocalDate today = LocalDate.now(clock);
		List<Membership> memberships = membershipRepository.findMyMembershipsWithGroup(userId);
		if (memberships.isEmpty()) {
			return List.of();
		}
		Map<Long, Long> counts = membershipRepository
			.countByGroupIds(memberships.stream().map(m -> m.getGroup().getId()).toList())
			.stream()
			.collect(Collectors.toMap(row -> (Long) row[0], row -> (Long) row[1]));
		return memberships.stream().map(m -> {
			BetGroup g = m.getGroup();
			return new GroupSummary(g.getId(), g.getGoal(), g.getStartDate(), g.getEndDate(),
					GroupPhase.of(g.getStartDate(), g.getEndDate(), today), m.getRole(),
					counts.getOrDefault(g.getId(), 0L).intValue());
		}).toList();
	}

	/** 그룹 상세. 구성원만 볼 수 있다(FR-010). */
	@Transactional(readOnly = true)
	public GroupDetail detail(Long userId, Long groupId) {
		Membership me = groupAccess.requireMember(userId, groupId);
		return detail(me.getGroup(), me, LocalDate.now(clock));
	}

	private GroupDetail detail(BetGroup group, Membership me, LocalDate today) {
		List<Member> members = membershipRepository.findMembersWithUser(group.getId())
			.stream()
			.map(Member::from)
			.toList();
		return new GroupDetail(group.getId(), group.getGoal(), group.getStartDate(), group.getEndDate(),
				GroupPhase.of(group.getStartDate(), group.getEndDate(), today), me.getRole(), members.size(),
				group.getDailyFine(), group.getFineCap(), group.getInviteCode(), members);
	}

	/**
	 * 영문 대문자와 숫자를 섞은 8자리 무작위 코드. 기존 코드와 겹치지 않을 때까지 다시 만든다(FR-007).
	 * 시연 데이터(DemoSeedService)도 이것으로 코드를 만든다.
	 */
	public String newInviteCode() {
		while (true) {
			StringBuilder code = new StringBuilder(INVITE_CODE_LENGTH);
			for (int i = 0; i < INVITE_CODE_LENGTH; i++) {
				code.append(INVITE_CODE_CHARS.charAt(random.nextInt(INVITE_CODE_CHARS.length())));
			}
			String candidate = code.toString();
			boolean mixed = candidate.chars().anyMatch(Character::isLetter)
					&& candidate.chars().anyMatch(Character::isDigit);
			if (mixed && !betGroupRepository.existsByInviteCode(candidate)) {
				return candidate;
			}
		}
	}

}
