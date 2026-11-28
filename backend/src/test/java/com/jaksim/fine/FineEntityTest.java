package com.jaksim.fine;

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
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

/** data-model.md의 fine 테이블. */
@DataJpaTest
class FineEntityTest {

	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 0, 0, 5);
	static final LocalDate YESTERDAY = LocalDate.of(2026, 11, 25);

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	FineRepository fineRepository;

	BetGroup group;
	BetGroup otherGroup;
	Membership owner;
	Membership friend;
	Membership otherGroupMember;

	@BeforeEach
	void setUp() {
		User ownerUser = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		User friendUser = userRepository.save(new User("friend01", "$2a$hash", "친구", NOW));
		group = betGroupRepository.save(new BetGroup("매일 운동", YESTERDAY.minusDays(3), YESTERDAY.plusDays(10), 1000,
				null, "ABCD1234", ownerUser, NOW));
		otherGroup = betGroupRepository.save(new BetGroup("매일 독서", YESTERDAY.minusDays(3), YESTERDAY.plusDays(10),
				500, null, "WXYZ9876", ownerUser, NOW));
		owner = membershipRepository.save(new Membership(group, ownerUser, MemberRole.OWNER, NOW, YESTERDAY));
		friend = membershipRepository.save(new Membership(group, friendUser, MemberRole.MEMBER, NOW, YESTERDAY));
		otherGroupMember = membershipRepository
			.save(new Membership(otherGroup, ownerUser, MemberRole.OWNER, NOW, YESTERDAY));
	}

	@Test
	void 벌금_기록을_저장하고_모든_필드를_읽는다() {
		Fine saved = fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.MISSED, NOW));

		Fine found = fineRepository.findById(saved.getId()).orElseThrow();
		assertThat(found.getMembership().getId()).isEqualTo(friend.getId());
		assertThat(found.getFineDate()).isEqualTo(YESTERDAY);
		assertThat(found.getAmount()).isEqualTo(1000);
		assertThat(found.getReason()).isEqualTo(FineReason.MISSED);
		assertThat(found.isCancelled()).isFalse();
		assertThat(found.getCancelledAt()).isNull();
		assertThat(found.getCreatedAt()).isEqualTo(NOW);
	}

	@Test
	void 사유는_반려일_수도_있다() {
		Fine saved = fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.REJECTED, NOW));

		assertThat(fineRepository.findById(saved.getId()).orElseThrow().getReason()).isEqualTo(FineReason.REJECTED);
	}

	@Test
	void 취소하면_취소_표시와_시각이_남고_기록은_지워지지_않는다() {
		Fine fine = fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.MISSED, NOW));

		fine.cancel(NOW.plusHours(3));
		fineRepository.flush();

		Fine found = fineRepository.findById(fine.getId()).orElseThrow();
		assertThat(found.isCancelled()).isTrue();
		assertThat(found.getCancelledAt()).isEqualTo(NOW.plusHours(3));
	}

	@Test
	void 같은_구성원의_같은_날짜에는_벌금을_두_번_저장할_수_없다() {
		fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.MISSED, NOW));

		assertThatThrownBy(
				() -> fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.REJECTED, NOW)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

	@Test
	void 다른_사람이나_다른_날짜면_저장할_수_있다() {
		fineRepository.saveAndFlush(new Fine(friend, YESTERDAY, 1000, FineReason.MISSED, NOW));
		fineRepository.saveAndFlush(new Fine(owner, YESTERDAY, 1000, FineReason.MISSED, NOW));
		fineRepository.saveAndFlush(new Fine(friend, YESTERDAY.minusDays(1), 1000, FineReason.MISSED, NOW));

		assertThat(fineRepository.count()).isEqualTo(3);
	}

	@Test
	void 그룹의_벌금을_최신_날짜부터_읽고_다른_그룹의_벌금은_섞이지_않는다() {
		Fine older = fineRepository.save(new Fine(friend, YESTERDAY.minusDays(1), 1000, FineReason.MISSED, NOW));
		Fine newerOwner = fineRepository.save(new Fine(owner, YESTERDAY, 1000, FineReason.MISSED, NOW));
		Fine newerFriend = fineRepository.save(new Fine(friend, YESTERDAY, 1000, FineReason.REJECTED, NOW));
		fineRepository.save(new Fine(otherGroupMember, YESTERDAY, 500, FineReason.MISSED, NOW));
		fineRepository.flush();

		assertThat(fineRepository.findByGroupIdNewestFirst(group.getId()))
			.extracting(Fine::getId)
			.containsExactly(newerFriend.getId(), newerOwner.getId(), older.getId());
	}

}
