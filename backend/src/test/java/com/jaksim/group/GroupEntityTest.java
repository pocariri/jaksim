package com.jaksim.group;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;

@DataJpaTest
class GroupEntityTest {

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 12, 0);
	static final LocalDate TODAY = NOW.toLocalDate();

	User owner;
	User friend;

	@BeforeEach
	void setUp() {
		owner = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		friend = userRepository.save(new User("friend01", "$2a$hash", "친구", NOW));
	}

	private BetGroup group(String inviteCode, Integer fineCap) {
		return new BetGroup("매일 운동", TODAY, TODAY.plusDays(13), 1000, fineCap, inviteCode, owner, NOW);
	}

	@Test
	void 그룹과_구성원을_저장하고_읽는다() {
		BetGroup saved = betGroupRepository.saveAndFlush(group("ABCD1234", 5000));
		membershipRepository.saveAndFlush(new Membership(saved, owner, MemberRole.OWNER, NOW, TODAY));

		BetGroup found = betGroupRepository.findByInviteCode("ABCD1234").orElseThrow();
		assertThat(found.getGoal()).isEqualTo("매일 운동");
		assertThat(found.getStartDate()).isEqualTo(TODAY);
		assertThat(found.getEndDate()).isEqualTo(TODAY.plusDays(13));
		assertThat(found.getDailyFine()).isEqualTo(1000);
		assertThat(found.getFineCap()).isEqualTo(5000);
		assertThat(found.getOwner().getId()).isEqualTo(owner.getId());
		assertThat(found.getLastSettledDate()).isNull();
		assertThat(found.getCreatedAt()).isEqualTo(NOW);

		Membership membership = membershipRepository.findByGroupIdAndUserId(saved.getId(), owner.getId()).orElseThrow();
		assertThat(membership.getRole()).isEqualTo(MemberRole.OWNER);
		assertThat(membership.getJoinedAt()).isEqualTo(NOW);
		assertThat(membership.getJoinedDate()).isEqualTo(TODAY);
	}

	@Test
	void 상한은_비워_둘_수_있다() {
		BetGroup saved = betGroupRepository.saveAndFlush(group("ABCD1234", null));

		assertThat(betGroupRepository.findById(saved.getId()).orElseThrow().getFineCap()).isNull();
	}

	@Test
	void 같은_초대_코드는_두_번_저장할_수_없다() {
		betGroupRepository.saveAndFlush(group("ABCD1234", null));

		assertThatThrownBy(() -> betGroupRepository.saveAndFlush(group("ABCD1234", null)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 같은_사람이_같은_그룹에_두_번_들어갈_수_없다() {
		BetGroup saved = betGroupRepository.saveAndFlush(group("ABCD1234", null));
		membershipRepository.saveAndFlush(new Membership(saved, friend, MemberRole.MEMBER, NOW, TODAY));

		assertThatThrownBy(
				() -> membershipRepository.saveAndFlush(new Membership(saved, friend, MemberRole.MEMBER, NOW, TODAY)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

}
