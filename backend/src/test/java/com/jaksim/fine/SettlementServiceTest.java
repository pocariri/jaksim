package com.jaksim.fine;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationService;
import com.jaksim.certification.dto.CertificationResponse;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.ApiSteps;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 자정 정산(spec.md US4 시나리오 1~5와 Edge Case, data-model.md "정산 대상 날짜", "벌금 맞추기").
 *
 * <pre>
 * 그룹 기간 2026-11-20(금) ~ 2026-11-26(목), 하루 벌금 1,000원, 상한 없음(상한 테스트만 따로).
 * 앨리스(방장)는 시작 전날(11-19)에, 밥은 시작일(11-20)에 참여했다.
 * 캐럴은 필요한 테스트에서만 기간 중간(11-23)에 참여시킨다.
 * </pre>
 *
 * 시계는 고정한다. "자정 직후"는 00:00:05로 둔다. 금액 기대값은 숫자로 적는다.
 */
@SpringBootTest
@Import(TestClockConfig.class)
class SettlementServiceTest {

	static final LocalDate START = LocalDate.of(2026, 11, 20);
	static final LocalDate END = LocalDate.of(2026, 11, 26);
	static final Path PHOTO_DIR = tempDir();

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@Autowired
	SettlementService settlementService;

	@Autowired
	CertificationService certificationService;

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

	User aliceUser;
	User bobUser;
	BetGroup group;
	Membership alice;
	Membership bob;

	@BeforeEach
	void setUp() {
		cleanUp();
		clock.set(START.minusDays(1).atTime(10, 0));
		aliceUser = userRepository.save(new User("alice01", "$2a$hash", "앨리스", LocalDateTime.now(clock)));
		bobUser = userRepository.save(new User("bob01", "$2a$hash", "밥", LocalDateTime.now(clock)));
		group = newGroup("ABCD1234", null, START, END);
		alice = join(group, aliceUser, MemberRole.OWNER, START.minusDays(1).atTime(10, 0));
		bob = join(group, bobUser, MemberRole.MEMBER, START.atTime(8, 0));
	}

	@AfterEach
	void cleanUp() {
		fineRepository.deleteAllInBatch();
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-settle-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private BetGroup newGroup(String inviteCode, Integer fineCap, LocalDate start, LocalDate end) {
		return betGroupRepository.save(new BetGroup("매일 운동", start, end, 1000, fineCap, inviteCode, aliceUser,
				start.minusDays(1).atTime(10, 0)));
	}

	private Membership join(BetGroup g, User user, MemberRole role, LocalDateTime joinedAt) {
		return membershipRepository.save(new Membership(g, user, role, joinedAt, joinedAt.toLocalDate()));
	}

	private Certification certify(Membership m, LocalDate date) {
		return certificationRepository.save(new Certification(m, date, "x.jpg", "image/jpeg", date.atTime(9, 0)));
	}

	/** 반려 기능(US6) 전이라 DB에서 직접 반려 상태로 바꾼다. */
	private void reject(Certification c, LocalDateTime at) {
		jdbcTemplate.update("update certification set status = 'REJECTED', rejected_at = ? where id = ?", at,
				c.getId());
	}

	/** 그날 자정 직후(00:00:05)로 시계를 맞추고 어제까지 정산한다. */
	private SettlementResult settleJustAfterMidnight(LocalDate day) {
		clock.set(day.atTime(0, 0, 5));
		return settlementService.settleThroughYesterday();
	}

	private List<Fine> fines(Membership m) {
		return fineRepository.findAll()
			.stream()
			.filter(f -> f.getMembership().getId().equals(m.getId()))
			.sorted(Comparator.comparing(Fine::getFineDate))
			.toList();
	}

	private List<LocalDate> fineDates(Membership m) {
		return fines(m).stream().map(Fine::getFineDate).toList();
	}

	private int sum(Membership m) {
		return fines(m).stream().filter(f -> !f.isCancelled()).mapToInt(Fine::getAmount).sum();
	}

	private LocalDate lastSettled(BetGroup g) {
		return betGroupRepository.findById(g.getId()).orElseThrow().getLastSettledDate();
	}

	private static LocalDate d(int dayOfNovember) {
		return LocalDate.of(2026, 11, dayOfNovember);
	}

	// US4 시나리오 1·2, Independent Test: 인증하지 않은 사람에게만 하루 벌금이 붙는다.
	@Test
	void 자정이_지나면_전날_인증하지_않은_사람에게만_하루_벌금이_붙는다() {
		certify(alice, d(20));

		SettlementResult result = settleJustAfterMidnight(d(21));

		assertThat(fines(alice)).isEmpty();
		assertThat(fines(bob)).hasSize(1);
		Fine fine = fines(bob).getFirst();
		assertThat(fine.getFineDate()).isEqualTo(d(20));
		assertThat(fine.getAmount()).isEqualTo(1000);
		assertThat(fine.getReason()).isEqualTo(FineReason.MISSED);
		assertThat(fine.isCancelled()).isFalse();
		assertThat(fine.getCreatedAt()).isEqualTo(LocalDateTime.of(2026, 11, 21, 0, 0, 5));
		assertThat(sum(bob)).isEqualTo(1000);
		assertThat(lastSettled(group)).isEqualTo(d(20));
		assertThat(result).isEqualTo(new SettlementResult(d(20), 1, 1, 0));
	}

	// US4 시나리오 3, FR-022, SC-008: 여러 번 실행해도 결과가 같다.
	@Test
	void 같은_날에_두_번_세_번_실행해도_벌금_행_수와_합이_같다() {
		certify(alice, d(20));
		certify(bob, d(21));

		// 11-20 ~ 11-22 정산. 앨리스는 21, 22일, 밥은 20, 22일을 빠졌다.
		settleJustAfterMidnight(d(23));
		assertThat(fineRepository.count()).isEqualTo(4);
		assertThat(sum(alice)).isEqualTo(2000);
		assertThat(sum(bob)).isEqualTo(2000);

		SettlementResult second = settleJustAfterMidnight(d(23));
		clock.set(d(23).atTime(18, 0));
		SettlementResult third = settlementService.settleThroughYesterday();
		SettlementResult manual = settlementService.settleThrough(d(21));

		assertThat(fineRepository.count()).isEqualTo(4);
		assertThat(sum(alice)).isEqualTo(2000);
		assertThat(sum(bob)).isEqualTo(2000);
		assertThat(second.finesCreated()).isZero();
		assertThat(third.finesCreated()).isZero();
		assertThat(manual.finesCreated()).isZero();
		assertThat(lastSettled(group)).isEqualTo(d(22));
	}

	// US4 시나리오 4: 시작 전에는 벌금이 붙지 않는다.
	@Test
	void 시작_전에는_자정이_지나도_벌금이_없고_정산_날짜도_비어_있다() {
		SettlementResult result = settleJustAfterMidnight(START);

		assertThat(fineRepository.count()).isZero();
		assertThat(lastSettled(group)).isNull();
		assertThat(result).isEqualTo(new SettlementResult(d(19), 0, 0, 0));
	}

	// US4 시나리오 4: 끝난 그룹에는 종료일 뒤의 벌금이 붙지 않는다.
	@Test
	void 종료_뒤에는_종료일_다음_날부터의_벌금이_붙지_않는다() {
		settleJustAfterMidnight(d(27));
		assertThat(fineRepository.count()).isEqualTo(14);

		SettlementResult later = settleJustAfterMidnight(d(30));

		assertThat(fineRepository.count()).isEqualTo(14);
		assertThat(fineRepository.findAll()).allSatisfy(f -> assertThat(f.getFineDate()).isBeforeOrEqualTo(END));
		assertThat(lastSettled(group)).isEqualTo(END);
		assertThat(later).isEqualTo(new SettlementResult(d(29), 0, 0, 0));
	}

	// US4 시나리오 5, FR-025, Edge Case: 기간 중 참여자는 참여한 날부터, 시작 전 참여자는 시작일부터.
	@Test
	void 기간_중에_참여한_사람은_참여한_날부터_벌금_대상이고_시작_전에_참여한_사람은_시작일부터다() {
		User carolUser = userRepository.save(new User("carol01", "$2a$hash", "캐럴", LocalDateTime.now(clock)));
		Membership carol = join(group, carolUser, MemberRole.MEMBER, d(23).atTime(15, 0));

		settleJustAfterMidnight(d(26));

		assertThat(fineDates(carol)).containsExactly(d(23), d(24), d(25));
		assertThat(sum(carol)).isEqualTo(3000);
		// 앨리스는 11-19에 참여했지만 시작일(11-20)부터다.
		assertThat(fineDates(alice)).containsExactly(d(20), d(21), d(22), d(23), d(24), d(25));
		assertThat(sum(alice)).isEqualTo(6000);
	}

	// Edge Case, FR-023: 정산하지 못한 날이 있으면 다음 실행 때 빠진 날짜까지 한 번씩 계산한다.
	@Test
	void 정산하지_못한_날이_있으면_다음_실행_때_빠진_날짜를_한_번씩_따라잡는다() {
		certify(bob, d(22));
		settleJustAfterMidnight(d(21));
		assertThat(lastSettled(group)).isEqualTo(d(20));

		// 11-22, 11-23, 11-24 자정의 정산이 돌지 않았다.
		SettlementResult result = settleJustAfterMidnight(d(25));

		assertThat(fineDates(alice)).containsExactly(d(20), d(21), d(22), d(23), d(24));
		assertThat(fineDates(bob)).containsExactly(d(20), d(21), d(23), d(24));
		assertThat(sum(alice)).isEqualTo(5000);
		assertThat(sum(bob)).isEqualTo(4000);
		assertThat(lastSettled(group)).isEqualTo(d(24));
		assertThat(result.finesCreated()).isEqualTo(7);
	}

	// Edge Case: 자정 직전에 올리기 시작해 자정 뒤에 도착한 사진은 도착한 날의 인증이고 전날은 미인증이다.
	@Test
	void 자정_직전에_올리기_시작해_자정_뒤에_도착한_사진은_도착한_날의_인증이고_전날은_벌금이_붙는다() {
		clock.set(d(21).atTime(23, 59, 59));
		// 서버가 사진을 다 읽는 동안 자정이 지난다.
		MockMultipartFile slowPhoto = new MockMultipartFile("photo", "photo.jpg", "image/jpeg", ApiSteps.jpegBytes()) {
			@Override
			public InputStream getInputStream() throws IOException {
				clock.set(d(22).atTime(0, 0, 2));
				return super.getInputStream();
			}
		};

		CertificationResponse uploaded = certificationService.upload(bobUser.getId(), group.getId(), slowPhoto);
		assertThat(uploaded.date()).isEqualTo(d(22));

		settleJustAfterMidnight(d(23));

		assertThat(fineDates(bob)).containsExactly(d(20), d(21));
		assertThat(fines(bob)).extracting(Fine::getReason).containsOnly(FineReason.MISSED);
		assertThat(sum(bob)).isEqualTo(2000);
	}

	// FR-021: 종료일의 벌금은 종료 다음 날 자정에 붙는다. 정산할 그룹을 phase로 거르지 않는다.
	@Test
	void 종료일의_벌금은_종료_다음_날_자정_정산에서_붙는다() {
		settleJustAfterMidnight(END);
		clock.set(END.atTime(23, 0));
		settlementService.settleThroughYesterday();
		assertThat(fineDates(bob)).doesNotContain(END);

		// 종료 다음 날(GRACE) 00:00 정산.
		SettlementResult result = settleJustAfterMidnight(d(27));

		assertThat(fineDates(bob)).contains(END);
		assertThat(fineDates(alice)).contains(END);
		assertThat(result).isEqualTo(new SettlementResult(END, 1, 2, 0));
		assertThat(lastSettled(group)).isEqualTo(END);
	}

	@Test
	void 종료_뒤_한참_지나서_처음_정산해도_phase와_상관없이_기간의_모든_날을_정산한다() {
		certify(alice, d(20));

		settleJustAfterMidnight(LocalDate.of(2026, 12, 5));

		assertThat(fineDates(alice)).containsExactly(d(21), d(22), d(23), d(24), d(25), d(26));
		assertThat(fineDates(bob)).hasSize(7);
		assertThat(sum(bob)).isEqualTo(7000);
		assertThat(lastSettled(group)).isEqualTo(END);
	}

	// data-model.md: last_settled_date가 비어 있으면 시작일부터 정산한다.
	@Test
	void 정산한_적이_없으면_시작일부터_어제까지_정산한다() {
		assertThat(lastSettled(group)).isNull();

		settleJustAfterMidnight(d(23));

		assertThat(fineDates(bob)).containsExactly(d(20), d(21), d(22));
		assertThat(sum(bob)).isEqualTo(3000);
		assertThat(lastSettled(group)).isEqualTo(d(22));
	}

	// data-model.md: 오늘과 앞으로의 날짜는 절대 정산하지 않는다.
	@Test
	void 오늘은_정산하지_않아_밤늦게_실행해도_오늘_벌금은_없고_그_뒤에_올린_인증이_살아_있다() {
		clock.set(d(22).atTime(23, 30));
		settlementService.settleThroughYesterday();
		assertThat(fineDates(bob)).containsExactly(d(20), d(21));
		assertThat(lastSettled(group)).isEqualTo(d(21));

		clock.set(d(22).atTime(23, 50));
		certify(bob, d(22));
		settleJustAfterMidnight(d(23));

		assertThat(fineDates(bob)).containsExactly(d(20), d(21));
	}

	@Test
	void 운영자_정산도_오늘이나_앞날을_주면_400으로_거부하고_아무것도_바꾸지_않는다() {
		clock.set(d(22).atTime(12, 0));

		for (LocalDate date : List.of(d(22), d(23), d(30))) {
			assertThatThrownBy(() -> settlementService.settleThrough(date)).isInstanceOfSatisfying(ApiException.class,
					e -> assertThat(e.getErrorCode()).isEqualTo(ErrorCode.SETTLE_DATE_NOT_PAST));
		}
		assertThat(ErrorCode.SETTLE_DATE_NOT_PAST.getStatus().value()).isEqualTo(400);
		assertThat(fineRepository.count()).isZero();
		assertThat(lastSettled(group)).isNull();
	}

	@Test
	void 운영자_정산은_지정한_날짜까지만_정산한다() {
		clock.set(d(25).atTime(12, 0));

		SettlementResult first = settlementService.settleThrough(d(21));

		assertThat(fineDates(bob)).containsExactly(d(20), d(21));
		assertThat(lastSettled(group)).isEqualTo(d(21));
		assertThat(first).isEqualTo(new SettlementResult(d(21), 1, 4, 0));

		SettlementResult next = settlementService.settleThrough(d(22));
		assertThat(fineDates(bob)).containsExactly(d(20), d(21), d(22));
		assertThat(next).isEqualTo(new SettlementResult(d(22), 1, 2, 0));
	}

	// FR-029, Edge Case: 인정된 인증 없이 반려된 인증만 있는 날은 사유 "반려". 자정 뒤 정산 전에 반려돼도 한 번만.
	@Test
	void 반려된_인증만_있는_날의_벌금_사유는_반려이고_한_번만_붙는다() {
		Certification bobCert = certify(bob, d(20));
		certify(alice, d(20));
		reject(bobCert, d(21).atTime(0, 0, 1));

		settleJustAfterMidnight(d(21));
		settleJustAfterMidnight(d(21));

		assertThat(fines(bob)).hasSize(1);
		assertThat(fines(bob).getFirst().getReason()).isEqualTo(FineReason.REJECTED);
		assertThat(sum(bob)).isEqualTo(1000);
		assertThat(fines(alice)).isEmpty();
	}

	@Test
	void 반려된_인증이_있어도_그날_인정된_인증이_있으면_벌금이_없다() {
		Certification first = certify(bob, d(20));
		reject(first, d(20).atTime(10, 0));
		certify(bob, d(20));

		settleJustAfterMidnight(d(21));

		assertThat(fines(bob)).isEmpty();
	}

	// US7, Edge Case: 상한에 닿아도 벌금 기록은 계속 쌓이고, 누적 벌금만 상한에서 멈춘다.
	@Test
	void 상한이_있어도_벌금_기록은_날마다_남고_누적_벌금만_상한에서_멈춘다() {
		BetGroup capped = newGroup("CAPP1234", 2000, START, END);
		Membership dave = join(capped, bobUser, MemberRole.OWNER, START.atTime(7, 0));

		settleJustAfterMidnight(d(24));

		assertThat(fineDates(dave)).containsExactly(d(20), d(21), d(22), d(23));
		assertThat(sum(dave)).isEqualTo(4000);
		assertThat(FineTotals.of(fines(dave), 2000)).isEqualTo(new FineTotals(4000, 2000, true));
	}

	// Edge Case: 구성원이 한 명뿐인 그룹도 정상 동작한다. 여러 그룹을 한 번에 정산한다.
	@Test
	void 구성원이_한_명뿐인_그룹도_다른_그룹과_함께_정산된다() {
		BetGroup solo = newGroup("SOLO1234", null, d(22), d(28));
		Membership soloOwner = join(solo, aliceUser, MemberRole.OWNER, d(21).atTime(9, 0));
		certify(soloOwner, d(23));

		SettlementResult result = settleJustAfterMidnight(d(25));

		assertThat(fineDates(soloOwner)).containsExactly(d(22), d(24));
		assertThat(lastSettled(solo)).isEqualTo(d(24));
		assertThat(fineDates(bob)).hasSize(5);
		assertThat(result).isEqualTo(new SettlementResult(d(24), 2, 12, 0));
	}

	// SC-004: 사람별 벌금 합이 "하루 벌금 × 벌금 대상 날 수"와 한 건도 어긋나지 않는다.
	@Test
	void 벌금_합이_손으로_센_빠진_날_수와_맞는다() {
		User carolUser = userRepository.save(new User("carol01", "$2a$hash", "캐럴", LocalDateTime.now(clock)));
		Membership carol = join(group, carolUser, MemberRole.MEMBER, d(23).atTime(15, 0));
		for (LocalDate date : List.of(d(20), d(22), d(23), d(26))) {
			certify(alice, date);
		}
		for (LocalDate date : List.of(d(21), d(24), d(25))) {
			certify(bob, date);
		}
		certify(carol, d(24));

		settleJustAfterMidnight(d(27));

		// 앨리스: 21, 24, 25 → 3일. 밥: 20, 22, 23, 26 → 4일. 캐럴: 23, 25, 26 → 3일.
		assertThat(sum(alice)).isEqualTo(3000);
		assertThat(sum(bob)).isEqualTo(4000);
		assertThat(sum(carol)).isEqualTo(3000);
		assertThat(fineRepository.count()).isEqualTo(10);
	}

}
