package com.jaksim.common;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

@SpringBootTest
class GroupAccessTest {

	@Autowired
	GroupAccess groupAccess;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 12, 0);

	User owner;
	User member;
	User stranger;
	BetGroup group;

	@BeforeEach
	void setUp() {
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		owner = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		member = userRepository.save(new User("member01", "$2a$hash", "구성원", NOW));
		stranger = userRepository.save(new User("stranger1", "$2a$hash", "남", NOW));
		group = betGroupRepository.save(new BetGroup("매일 운동", LocalDate.of(2026, 11, 26),
				LocalDate.of(2026, 12, 9), 1000, null, "ACCE5555", owner, NOW));
		membershipRepository.save(new Membership(group, owner, MemberRole.OWNER, NOW, NOW.toLocalDate()));
		membershipRepository.save(new Membership(group, member, MemberRole.MEMBER, NOW, NOW.toLocalDate()));
	}

	@Test
	void 구성원이면_그_구성원_자격을_돌려준다() {
		Membership membership = groupAccess.requireMember(member.getId(), group.getId());

		assertThat(membership.getRole()).isEqualTo(MemberRole.MEMBER);
		assertThat(membership.getUser().getId()).isEqualTo(member.getId());
	}

	@Test
	void 구성원이_아니면_403이다() {
		assertThatThrownBy(() -> groupAccess.requireMember(stranger.getId(), group.getId()))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
	}

	@Test
	void 없는_그룹이면_404다() {
		assertThatThrownBy(() -> groupAccess.requireMember(member.getId(), 999999L))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
		assertThatThrownBy(() -> groupAccess.requireOwner(owner.getId(), 999999L))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.NOT_FOUND));
	}

	@Test
	void 방장이면_방장_구성원_자격을_돌려준다() {
		assertThat(groupAccess.requireOwner(owner.getId(), group.getId()).getRole()).isEqualTo(MemberRole.OWNER);
	}

	@Test
	void 방장이_아닌_구성원이나_구성원이_아닌_사람이_방장_권한을_요구하면_403이다() {
		assertThatThrownBy(() -> groupAccess.requireOwner(member.getId(), group.getId()))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
		assertThatThrownBy(() -> groupAccess.requireOwner(stranger.getId(), group.getId()))
			.isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.FORBIDDEN));
	}

}
