package com.jaksim.exemption;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;

/** data-model.md의 exemption 테이블(면제 신청). */
@DataJpaTest
class ExemptionEntityTest {

	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 9, 0);
	static final LocalDate TODAY = LocalDate.of(2026, 11, 26);

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	ExemptionRepository exemptionRepository;

	BetGroup group;
	Membership owner;
	Membership friend;
	Membership otherGroupMember;

	@BeforeEach
	void setUp() {
		User ownerUser = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		User friendUser = userRepository.save(new User("friend01", "$2a$hash", "친구", NOW));
		group = betGroupRepository.save(new BetGroup("매일 운동", TODAY.minusDays(3), TODAY.plusDays(10), 1000, null,
				"ABCD1234", ownerUser, NOW));
		BetGroup otherGroup = betGroupRepository.save(new BetGroup("매일 독서", TODAY.minusDays(3), TODAY.plusDays(10),
				500, null, "WXYZ9876", ownerUser, NOW));
		owner = membershipRepository.save(new Membership(group, ownerUser, MemberRole.OWNER, NOW, TODAY));
		friend = membershipRepository.save(new Membership(group, friendUser, MemberRole.MEMBER, NOW, TODAY));
		otherGroupMember = membershipRepository
			.save(new Membership(otherGroup, friendUser, MemberRole.MEMBER, NOW, TODAY));
	}

	@Test
	void 면제_신청을_저장하면_대기_상태이고_모든_필드를_읽는다() {
		Exemption saved = exemptionRepository.saveAndFlush(new Exemption(friend, TODAY, "병원 진료", NOW));

		Exemption found = exemptionRepository.findById(saved.getId()).orElseThrow();
		assertThat(found.getMembership().getId()).isEqualTo(friend.getId());
		assertThat(found.getExemptDate()).isEqualTo(TODAY);
		assertThat(found.getReason()).isEqualTo("병원 진료");
		assertThat(found.getStatus()).isEqualTo(ExemptionStatus.PENDING);
		assertThat(found.getCreatedAt()).isEqualTo(NOW);
		assertThat(found.getDecidedAt()).isNull();
	}

	@Test
	void 대기_중인_신청을_승인하면_승인_상태와_처리_시각이_남는다() {
		Exemption exemption = exemptionRepository.saveAndFlush(new Exemption(friend, TODAY, "병원 진료", NOW));

		exemption.approve(NOW.plusHours(1));
		exemptionRepository.flush();

		Exemption found = exemptionRepository.findById(exemption.getId()).orElseThrow();
		assertThat(found.getStatus()).isEqualTo(ExemptionStatus.APPROVED);
		assertThat(found.getDecidedAt()).isEqualTo(NOW.plusHours(1));
	}

	@Test
	void 대기_중인_신청을_거절하면_거절_상태와_처리_시각이_남는다() {
		Exemption exemption = exemptionRepository.saveAndFlush(new Exemption(friend, TODAY, "병원 진료", NOW));

		exemption.reject(NOW.plusHours(2));
		exemptionRepository.flush();

		Exemption found = exemptionRepository.findById(exemption.getId()).orElseThrow();
		assertThat(found.getStatus()).isEqualTo(ExemptionStatus.REJECTED);
		assertThat(found.getDecidedAt()).isEqualTo(NOW.plusHours(2));
	}

	@Test
	void 이미_처리된_신청은_다시_승인하거나_거절할_수_없다() {
		Exemption approved = new Exemption(friend, TODAY, "병원 진료", NOW);
		approved.approve(NOW);
		Exemption rejected = new Exemption(friend, TODAY.plusDays(1), "출장", NOW);
		rejected.reject(NOW);

		assertThatThrownBy(() -> approved.approve(NOW)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> approved.reject(NOW)).isInstanceOf(IllegalStateException.class);
		assertThatThrownBy(() -> rejected.approve(NOW)).isInstanceOf(IllegalStateException.class);
		assertThat(approved.getStatus()).isEqualTo(ExemptionStatus.APPROVED);
		assertThat(rejected.getStatus()).isEqualTo(ExemptionStatus.REJECTED);
	}

	// 처리 기간(종료 다음 날 끝)이 지난 PENDING은 조회할 때 REJECTED로 본다. 저장된 값은 바꾸지 않는다.
	@Test
	void 처리_기간이_지난_대기_신청은_거절로_보이고_그_전에는_대기로_보인다() {
		Exemption pending = new Exemption(friend, TODAY, "병원 진료", NOW);
		LocalDate end = group.getEndDate();

		assertThat(pending.effectiveStatus(group, end.plusDays(1))).isEqualTo(ExemptionStatus.PENDING);
		assertThat(pending.effectiveStatus(group, end.plusDays(2))).isEqualTo(ExemptionStatus.REJECTED);
		assertThat(pending.getStatus()).isEqualTo(ExemptionStatus.PENDING);

		Exemption approved = new Exemption(friend, TODAY, "병원 진료", NOW);
		approved.approve(NOW);
		assertThat(approved.effectiveStatus(group, end.plusDays(30))).isEqualTo(ExemptionStatus.APPROVED);
	}

	@Test
	void 대기나_승인_상태의_신청이_있는지_찾는다() {
		Exemption first = exemptionRepository.save(new Exemption(friend, TODAY, "병원 진료", NOW));
		first.reject(NOW);
		exemptionRepository.flush();
		List<ExemptionStatus> active = List.of(ExemptionStatus.PENDING, ExemptionStatus.APPROVED);

		assertThat(exemptionRepository.existsByMembershipIdAndExemptDateAndStatusIn(friend.getId(), TODAY, active))
			.isFalse();

		exemptionRepository.saveAndFlush(new Exemption(friend, TODAY, "다시 신청", NOW));
		assertThat(exemptionRepository.existsByMembershipIdAndExemptDateAndStatusIn(friend.getId(), TODAY, active))
			.isTrue();
		assertThat(exemptionRepository.existsByMembershipIdAndExemptDateAndStatusIn(owner.getId(), TODAY, active))
			.isFalse();
	}

	@Test
	void 승인된_면제가_있는지_찾는다() {
		Exemption pending = exemptionRepository.saveAndFlush(new Exemption(friend, TODAY, "병원 진료", NOW));
		assertThat(exemptionRepository.existsByMembershipIdAndExemptDateAndStatus(friend.getId(), TODAY,
				ExemptionStatus.APPROVED))
			.isFalse();

		pending.approve(NOW);
		exemptionRepository.flush();
		assertThat(exemptionRepository.existsByMembershipIdAndExemptDateAndStatus(friend.getId(), TODAY,
				ExemptionStatus.APPROVED))
			.isTrue();
	}

	@Test
	void 그룹의_신청을_최근에_낸_순으로_읽고_다른_그룹의_신청은_섞이지_않는다() {
		Exemption older = exemptionRepository.save(new Exemption(friend, TODAY.plusDays(2), "출장", NOW));
		Exemption newer = exemptionRepository.save(new Exemption(owner, TODAY, "가족 행사", NOW.plusMinutes(5)));
		exemptionRepository.save(new Exemption(otherGroupMember, TODAY, "다른 그룹", NOW.plusMinutes(9)));
		exemptionRepository.flush();

		assertThat(exemptionRepository.findByGroupIdNewestFirst(group.getId())).extracting(Exemption::getId)
			.containsExactly(newer.getId(), older.getId());
		assertThat(exemptionRepository.findByMembershipIdNewestFirst(friend.getId())).extracting(Exemption::getId)
			.containsExactly(older.getId());
		assertThat(exemptionRepository.findGroupIdById(older.getId())).contains(group.getId());
	}

	@Test
	void 그룹의_승인된_면제만_읽는다() {
		Exemption approved = exemptionRepository.save(new Exemption(friend, TODAY, "병원 진료", NOW));
		approved.approve(NOW);
		exemptionRepository.save(new Exemption(friend, TODAY.plusDays(1), "대기", NOW));
		Exemption otherApproved = exemptionRepository.save(new Exemption(otherGroupMember, TODAY, "다른 그룹", NOW));
		otherApproved.approve(NOW);
		exemptionRepository.flush();

		assertThat(exemptionRepository.findByGroupIdAndStatus(group.getId(), ExemptionStatus.APPROVED))
			.extracting(Exemption::getId)
			.containsExactly(approved.getId());
	}

}
