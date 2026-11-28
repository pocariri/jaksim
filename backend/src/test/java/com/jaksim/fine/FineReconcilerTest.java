package com.jaksim.fine;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.fine.FineReconciler.Outcome;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * data-model.md "벌금 맞추기 (reconcile)" — 한 구성원의 한 날짜.
 * 벌금이 있어야 하는 조건: 날짜 ≥ 벌금 대상 시작일, 날짜 ≤ last_settled_date, APPROVED 인증 없음, APPROVED 면제 없음.
 * 그룹: 기간 11-20 ~ 11-26, 하루 벌금 700원(금액이 그룹 설정에서 오는지 보려고 1,000원이 아닌 값). 오늘 = 11-26 12:00.
 */
@DataJpaTest
@Import({ FineReconciler.class, TestClockConfig.class })
class FineReconcilerTest {

	static final LocalDate START = LocalDate.of(2026, 11, 20);
	static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 12, 0);

	@Autowired
	FineReconciler reconciler;

	@Autowired
	MutableClock clock;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	CertificationRepository certificationRepository;

	@Autowired
	FineRepository fineRepository;

	@Autowired
	JdbcTemplate jdbcTemplate;

	BetGroup group;
	Membership member;
	Membership lateJoiner;

	@BeforeEach
	void setUp() {
		clock.set(NOW);
		User owner = userRepository.save(new User("owner01", "$2a$hash", "방장", NOW));
		User late = userRepository.save(new User("late01", "$2a$hash", "늦게", NOW));
		group = betGroupRepository.save(new BetGroup("매일 운동", START, START.plusDays(6), 700, null, "ABCD1234",
				owner, NOW.minusDays(7)));
		group.markSettledThrough(LocalDate.of(2026, 11, 25));
		member = membershipRepository.save(new Membership(group, owner, MemberRole.OWNER, NOW.minusDays(7),
				START.minusDays(1)));
		lateJoiner = membershipRepository.save(new Membership(group, late, MemberRole.MEMBER,
				LocalDateTime.of(2026, 11, 23, 15, 0), LocalDate.of(2026, 11, 23)));
	}

	private static LocalDate d(int day) {
		return LocalDate.of(2026, 11, day);
	}

	private Certification certify(Membership m, LocalDate date) {
		return certificationRepository.saveAndFlush(new Certification(m, date, "x.jpg", "image/jpeg",
				date.atTime(9, 0)));
	}

	private void reject(Certification c) {
		jdbcTemplate.update("update certification set status = 'REJECTED', rejected_at = ? where id = ?", NOW,
				c.getId());
	}

	private List<Fine> fines() {
		fineRepository.flush();
		return fineRepository.findAll();
	}

	@Test
	void 정산이_끝난_날에_인정된_인증이_없으면_그룹의_하루_벌금으로_미인증_벌금을_만든다() {
		Outcome outcome = reconciler.reconcile(member, d(22), false);

		assertThat(outcome).isEqualTo(Outcome.CREATED);
		assertThat(fines()).singleElement().satisfies(f -> {
			assertThat(f.getMembership().getId()).isEqualTo(member.getId());
			assertThat(f.getFineDate()).isEqualTo(d(22));
			assertThat(f.getAmount()).isEqualTo(700);
			assertThat(f.getReason()).isEqualTo(FineReason.MISSED);
			assertThat(f.isCancelled()).isFalse();
			assertThat(f.getCreatedAt()).isEqualTo(NOW);
		});
	}

	@Test
	void 반려된_인증만_있으면_사유는_반려다() {
		reject(certify(member, d(22)));

		assertThat(reconciler.reconcile(member, d(22), false)).isEqualTo(Outcome.CREATED);
		assertThat(fines()).singleElement().extracting(Fine::getReason).isEqualTo(FineReason.REJECTED);
	}

	@Test
	void 인정된_인증이_있으면_벌금이_없다() {
		certify(member, d(22));

		assertThat(reconciler.reconcile(member, d(22), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();
	}

	@Test
	void 승인된_면제가_있으면_벌금이_없다() {
		assertThat(reconciler.reconcile(member, d(22), true)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();
	}

	@Test
	void last_settled_date가_비어_있으면_정산이_끝난_날이_없으므로_벌금이_없다() {
		group.markSettledThrough(null);

		assertThat(reconciler.reconcile(member, d(20), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();
	}

	@Test
	void 정산이_끝나지_않은_날에는_벌금이_없다() {
		assertThat(reconciler.reconcile(member, d(26), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();
	}

	@Test
	void 벌금_대상_시작일_전의_날짜에는_벌금이_없다() {
		assertThat(reconciler.reconcile(lateJoiner, d(22), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(reconciler.reconcile(member, d(19), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();

		assertThat(reconciler.reconcile(lateJoiner, d(23), false)).isEqualTo(Outcome.CREATED);
		assertThat(reconciler.reconcile(member, d(20), false)).isEqualTo(Outcome.CREATED);
	}

	@Test
	void 두_번_맞춰도_벌금은_하나다() {
		reconciler.reconcile(member, d(22), false);

		assertThat(reconciler.reconcile(member, d(22), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).hasSize(1);
	}

	// 면제 승인(US8)이 부를 경우: 조건이 거짓이 되면 취소되지 않은 벌금을 취소한다. 기록은 지우지 않는다.
	@Test
	void 벌금이_있는데_면제가_승인되면_벌금을_취소하고_기록은_남긴다() {
		reconciler.reconcile(member, d(22), false);
		clock.set(NOW.plusHours(1));

		assertThat(reconciler.reconcile(member, d(22), true)).isEqualTo(Outcome.CANCELLED);

		assertThat(fines()).singleElement().satisfies(f -> {
			assertThat(f.isCancelled()).isTrue();
			assertThat(f.getCancelledAt()).isEqualTo(NOW.plusHours(1));
			assertThat(f.getAmount()).isEqualTo(700);
		});
		assertThat(reconciler.reconcile(member, d(22), true)).isEqualTo(Outcome.UNCHANGED);
	}

	@Test
	void 벌금이_있는데_그날_인정된_인증이_있으면_벌금을_취소한다() {
		reconciler.reconcile(member, d(22), false);
		certify(member, d(22));

		assertThat(reconciler.reconcile(member, d(22), false)).isEqualTo(Outcome.CANCELLED);
		assertThat(fines()).singleElement().extracting(Fine::isCancelled).isEqualTo(true);
	}

	@Test
	void 취소된_기록이_있으면_조건이_참이어도_새로_만들지_않는다() {
		reconciler.reconcile(member, d(22), false);
		reconciler.reconcile(member, d(22), true);

		assertThat(reconciler.reconcile(member, d(22), false)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).singleElement().extracting(Fine::isCancelled).isEqualTo(true);
	}

	// 면제가 승인된 날의 인증이 반려되면 벌금을 기록하지 않는다(FR-029).
	@Test
	void 면제가_승인된_날의_인증이_반려돼도_벌금이_없다() {
		reject(certify(member, d(22)));

		assertThat(reconciler.reconcile(member, d(22), true)).isEqualTo(Outcome.UNCHANGED);
		assertThat(fines()).isEmpty();
	}

}
