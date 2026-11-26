package com.jaksim.common;

import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

/**
 * 그룹 API의 권한 검사(FR-010). 모든 그룹 API는 그룹 데이터를 읽거나 바꾸기 전에 이것을 부른다.
 * 없는 그룹 404, 구성원이 아니면 403, 방장이 아니면 403.
 */
@Component
public class GroupAccess {

	private final BetGroupRepository betGroupRepository;
	private final MembershipRepository membershipRepository;

	public GroupAccess(BetGroupRepository betGroupRepository, MembershipRepository membershipRepository) {
		this.betGroupRepository = betGroupRepository;
		this.membershipRepository = membershipRepository;
	}

	@Transactional(readOnly = true)
	public Membership requireMember(Long userId, Long groupId) {
		if (!betGroupRepository.existsById(groupId)) {
			throw new ApiException(ErrorCode.NOT_FOUND, "그룹을 찾을 수 없어요.");
		}
		return membershipRepository.findByGroupIdAndUserId(groupId, userId)
			.orElseThrow(() -> new ApiException(ErrorCode.FORBIDDEN, "이 그룹의 구성원만 볼 수 있어요."));
	}

	@Transactional(readOnly = true)
	public Membership requireOwner(Long userId, Long groupId) {
		Membership membership = requireMember(userId, groupId);
		if (membership.getRole() != MemberRole.OWNER) {
			throw new ApiException(ErrorCode.FORBIDDEN, "방장만 할 수 있어요.");
		}
		return membership;
	}

}
