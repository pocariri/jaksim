package com.jaksim.admin;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.exemption.ExemptionRepository;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.fine.FineRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 시연 데이터(contracts/api.md "시연 데이터의 내용"): 기간, 사람(방장은 가상 구성원), 벌금 설정,
 * 기간 중 참여자, 견본 사진, 인증 기록, 반려된 인증 1건(US6), 승인된 면제 1건(US8), 정산 함수로 만든 벌금(US4).
 * 고정 시계 기준 오늘 = 2026-11-26 → 기간 2026-11-12 ~ 2026-12-03. 테스트용 키와 비밀번호는 비밀이 아닌 아무 값이다.
 */
@SpringBootTest(properties = { "jaksim.admin-key=" + DemoSeedTest.KEY,
		"jaksim.demo-password=" + DemoSeedTest.DEMO_PASSWORD })
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class DemoSeedTest {

	static final String KEY = "test-admin-key";
	static final String DEMO_PASSWORD = "demo-pass-1234";
	static final LocalDate TODAY = TestClockConfig.TODAY;
	static final Path PHOTO_DIR = tempDir();

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@Autowired
	MockMvc mockMvc;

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
	ExemptionRepository exemptionRepository;

	@Autowired
	TransactionTemplate transactionTemplate;

	@BeforeEach
	void setUp() {
		clock.setToday(TODAY);
	}

	@AfterEach
	void cleanUp() throws IOException {
		exemptionRepository.deleteAllInBatch();
		fineRepository.deleteAllInBatch();
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			for (Path file : files.toList()) {
				Files.delete(file);
			}
		}
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-demo-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private String seed() throws Exception {
		return mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", KEY))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private MockHttpSession login(String loginId) throws Exception {
		MockHttpSession session = new MockHttpSession();
		mockMvc.perform(post("/api/auth/login").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"loginId\":\"%s\",\"password\":\"%s\"}".formatted(loginId, DEMO_PASSWORD)))
			.andExpect(status().isOk());
		return session;
	}

	private String board(MockHttpSession session, long groupId) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/board", groupId).session(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private static long groupId(String seed) {
		return ((Number) JsonPath.read(seed, "$.groupId")).longValue();
	}

	private static String loginIdWithRole(String seed, String role) {
		List<String> ids = JsonPath.read(seed, "$.accounts[?(@.role == '%s')].loginId".formatted(role));
		return ids.getFirst();
	}

	private long photoFileCount() throws IOException {
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			return files.count();
		}
	}

	@Test
	void 응답에_그룹_id와_초대_코드와_계정_다섯_개가_있고_비밀번호는_없다() throws Exception {
		String seed = seed();

		assertThat(groupId(seed)).isPositive();
		assertThat(JsonPath.<String>read(seed, "$.inviteCode")).matches("^[A-Z0-9]{8}$");
		List<Map<String, Object>> accounts = JsonPath.read(seed, "$.accounts");
		assertThat(accounts).hasSize(5);
		assertThat(accounts).allSatisfy(a -> assertThat(a).containsOnlyKeys("loginId", "displayName", "role"));
		assertThat(JsonPath.<List<String>>read(seed, "$.accounts[?(@.role == 'OWNER')].loginId")).hasSize(1);
		assertThat(JsonPath.<List<String>>read(seed, "$.accounts[?(@.role == 'MEMBER')].loginId")).hasSize(4);
		assertThat(JsonPath.<List<String>>read(seed, "$.accounts[*].loginId")).contains("demo").doesNotHaveDuplicates();
		assertThat(seed).doesNotContain(DEMO_PASSWORD);
	}

	@Test
	void 시연자_계정은_일반_구성원이고_방장은_가상_구성원이다() throws Exception {
		String seed = seed();

		assertThat(JsonPath.<List<String>>read(seed, "$.accounts[?(@.loginId == 'demo')].role"))
			.containsExactly("MEMBER");
		assertThat(loginIdWithRole(seed, "OWNER")).isNotEqualTo("demo");
	}

	@Test
	void 시연_계정으로_실제_로그인해_현황판을_볼_수_있다() throws Exception {
		String seed = seed();
		long groupId = groupId(seed);

		String presenterBoard = board(login("demo"), groupId);
		assertThat(JsonPath.<String>read(presenterBoard, "$.group.myRole")).isEqualTo("MEMBER");

		String ownerBoard = board(login(loginIdWithRole(seed, "OWNER")), groupId);
		assertThat(JsonPath.<String>read(ownerBoard, "$.group.myRole")).isEqualTo("OWNER");

		// 모든 계정이 같은 비밀번호로 로그인된다.
		for (String loginId : JsonPath.<List<String>>read(seed, "$.accounts[*].loginId")) {
			login(loginId);
		}
	}

	@Test
	void 기간은_오늘_14일_전부터_7일_뒤까지이고_하루_벌금_1000원_상한_5000원이다() throws Exception {
		String seed = seed();
		String board = board(login("demo"), groupId(seed));

		assertThat(JsonPath.<String>read(board, "$.group.startDate")).isEqualTo("2026-11-12");
		assertThat(JsonPath.<String>read(board, "$.group.endDate")).isEqualTo("2026-12-03");
		assertThat(JsonPath.<String>read(board, "$.group.phase")).isEqualTo("ACTIVE");
		assertThat(JsonPath.<Integer>read(board, "$.group.dailyFine")).isEqualTo(1000);
		assertThat(JsonPath.<Integer>read(board, "$.group.fineCap")).isEqualTo(5000);
		assertThat(JsonPath.<Integer>read(board, "$.group.memberCount")).isEqualTo(5);
		assertThat(JsonPath.<String>read(board, "$.group.inviteCode")).isEqualTo(JsonPath.read(seed, "$.inviteCode"));
		assertThat(JsonPath.<List<String>>read(board, "$.dates")).hasSize(22);
	}

	@Test
	void 방장이_맨_먼저_참여했고_기간_중간에_참여한_사람이_한_명_있다() throws Exception {
		String seed = seed();
		String board = board(login("demo"), groupId(seed));

		assertThat(JsonPath.<String>read(board, "$.group.members[0].role")).isEqualTo("OWNER");
		List<String> joinedDates = JsonPath.read(board, "$.group.members[*].joinedDate");
		assertThat(joinedDates.stream().filter(d -> !d.equals("2026-11-12"))).containsExactly("2026-11-19");

		// 중간 참여자의 참여 전 칸은 대상 아님이다.
		int midJoiner = joinedDates.indexOf("2026-11-19");
		List<String> statuses = JsonPath.read(board, "$.rows[%d].days[*].status".formatted(midJoiner));
		assertThat(statuses.subList(0, 7)).containsOnly("NOT_APPLICABLE");
		assertThat(statuses.get(7)).isNotEqualTo("NOT_APPLICABLE");
	}

	@Test
	void 지난날에는_인증과_미인증이_섞여_있고_오늘_이후는_아직_오지_않은_날이다() throws Exception {
		String seed = seed();
		String board = board(login("demo"), groupId(seed));

		List<String> pastStatuses = JsonPath.read(board, "$.rows[*].days[0:14].status");
		assertThat(pastStatuses).contains("CERTIFIED", "MISSED");
		List<String> futureStatuses = JsonPath.read(board, "$.rows[*].days[15:].status");
		assertThat(futureStatuses).containsOnly("FUTURE");
		// 순위가 의미 있게 갈리도록 사람마다 인증한 날 수가 고르지 않다.
		List<Integer> certifiedDays = JsonPath.read(board, "$.ranking[*].certifiedDays");
		assertThat(new HashSet<>(certifiedDays)).hasSizeGreaterThanOrEqualTo(3);
	}

	@Test
	void 시연자의_오늘_인증은_넣지_않아_바로_올릴_수_있다() throws Exception {
		String seed = seed();
		long groupId = groupId(seed);
		MockHttpSession presenter = login("demo");

		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(presenter))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.my.status").value("MISSED"))
			.andExpect(jsonPath("$.canUpload").value(true));
		// 다른 사람 가운데 오늘 이미 인증한 사람이 있어 폰 화면에 사진이 보인다.
		String today = mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(presenter))
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(JsonPath.<List<String>>read(today, "$.members[*].status")).contains("CERTIFIED");
	}

	// T048: 반려된 인증 1건. 시연자(일반 구성원)가 원래 빠진 날인 11-24(시작일부터 12번째 날)에 올렸다가 그날 밤 방장에게 반려됐다.
	// 원래 빠진 날에 넣었으므로 벌금 금액·공동 기금·순위는 그대로이고, 그날 벌금의 사유만 MISSED에서 REJECTED로 바뀐다.
	@Test
	void 반려된_인증이_시연자의_11월_24일에_한_건_있다() throws Exception {
		String seed = seed();
		long groupId = groupId(seed);

		List<Certification> rejected = certificationRepository.findAll()
			.stream()
			.filter(c -> c.getStatus() == CertificationStatus.REJECTED)
			.toList();
		assertThat(rejected).singleElement().satisfies(c -> {
			assertThat(c.getCertDate()).isEqualTo(LocalDate.of(2026, 11, 24));
			assertThat(c.getRejectedAt()).isEqualTo(LocalDate.of(2026, 11, 24).atTime(22, 0));
			assertThat(c.getUploadedAt()).isBefore(c.getRejectedAt());
		});
		long rejectedId = rejected.getFirst().getId();

		// 시연자(줄 3)의 11-24(칸 12)는 반려. 시연자에게는 인증 id가 없고, 방장에게는 있다. 이미 반려됐으니 반려 버튼은 없다.
		String presenterBoard = board(login("demo"), groupId);
		assertThat(JsonPath.<String>read(presenterBoard, "$.rows[3].displayName")).isEqualTo("시연자");
		assertThat(JsonPath.<Map<String, Object>>read(presenterBoard, "$.rows[3].days[12]"))
			.containsEntry("date", "2026-11-24")
			.containsEntry("status", "REJECTED")
			.containsEntry("certificationId", null);
		assertThat(JsonPath.<List<String>>read(presenterBoard, "$.rows[*].days[*].status")).containsOnlyOnce("REJECTED");
		String ownerBoard = board(login(loginIdWithRole(seed, "OWNER")), groupId);
		assertThat(JsonPath.<Map<String, Object>>read(ownerBoard, "$.rows[3].days[12]"))
			.containsEntry("certificationId", (int) rejectedId)
			.containsEntry("canReject", false);

		// 정산 내역: 11건 가운데 시연자의 11-24 한 건만 사유가 반려다.
		List<String> reasons = JsonPath.read(presenterBoard, "$.ledger[*].reason");
		assertThat(reasons.stream().filter("REJECTED"::equals)).hasSize(1);
		assertThat(reasons.stream().filter("MISSED"::equals)).hasSize(10);
		assertThat(JsonPath.<List<String>>read(presenterBoard, "$.ledger[?(@.reason == 'REJECTED')].displayName"))
			.containsExactly("시연자");
		assertThat(JsonPath.<List<String>>read(presenterBoard, "$.ledger[?(@.reason == 'REJECTED')].date"))
			.containsExactly("2026-11-24");

		// 시연자의 폰 화면에 반려 안내가 나온다.
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(login("demo")))
			.andExpect(jsonPath("$.myRejections.length()").value(1))
			.andExpect(jsonPath("$.myRejections[0].certificationId").value(rejectedId))
			.andExpect(jsonPath("$.myRejections[0].date").value("2026-11-24"))
			.andExpect(jsonPath("$.myRejections[0].rejectedAt").value("2026-11-24T22:00:00+09:00"));
	}

	// T057: 승인된 면제 1건. 기간 중간에 참여한 하준이 원래 빠진 날인 11-20(시작일부터 8번째 날)에 그날 아침 신청했고,
	// 방장이 바로 승인했다. 그날은 면제로 보이고 벌금이 붙지 않는다(하준의 누적 벌금 2,000원 → 1,000원).
	// 도윤의 상한 도달(6,000원 → 5,000원에서 멈춤)은 그대로 둔다.
	@Test
	void 승인된_면제가_하준의_11월_20일에_한_건_있고_그날은_면제로_보이며_벌금이_없다() throws Exception {
		String seed = seed();
		long groupId = groupId(seed);

		List<Object[]> rows = transactionTemplate.execute(status -> exemptionRepository.findAll()
			.stream()
			.map(e -> new Object[] { e.getMembership().getUser().getDisplayName(), e.getExemptDate(), e.getStatus(),
					e.getCreatedAt(), e.getDecidedAt(), e.getReason() })
			.toList());
		assertThat(rows).singleElement().satisfies(r -> {
			assertThat(r[0]).isEqualTo("하준");
			assertThat(r[1]).isEqualTo(LocalDate.of(2026, 11, 20));
			assertThat(r[2]).isEqualTo(ExemptionStatus.APPROVED);
			assertThat(r[3]).isEqualTo(LocalDate.of(2026, 11, 20).atTime(7, 10));
			assertThat(r[4]).isEqualTo(LocalDate.of(2026, 11, 20).atTime(8, 30));
			assertThat((String) r[5]).isNotBlank();
		});

		// 하준(줄 4)의 11-20(칸 8)은 면제다. 벌금 기록이 없다.
		String board = board(login("demo"), groupId);
		assertThat(JsonPath.<String>read(board, "$.rows[4].displayName")).isEqualTo("하준");
		assertThat(JsonPath.<Map<String, Object>>read(board, "$.rows[4].days[8]")).containsEntry("date", "2026-11-20")
			.containsEntry("status", "EXEMPT");
		assertThat(JsonPath.<List<String>>read(board, "$.rows[*].days[*].status")).containsOnlyOnce("EXEMPT");
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[?(@.displayName == '하준')].date"))
			.containsExactly("2026-11-24");

		// 하준은 자기 신청을, 방장은 그룹의 신청을 목록에서 본다. 시연자의 목록은 비어 있다.
		String mine = mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(login("demo4")))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		assertThat(JsonPath.<List<String>>read(mine, "$[*].status")).containsExactly("APPROVED");
		assertThat(JsonPath.<List<String>>read(mine, "$[*].decidedAt")).containsExactly("2026-11-20T08:30:00+09:00");
		mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(login(loginIdWithRole(seed, "OWNER"))))
			.andExpect(jsonPath("$.length()").value(1));
		mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(login("demo")))
			.andExpect(jsonPath("$.length()").value(0));
	}

	// T040: 시연 데이터는 정산 함수로 벌금을 만든다. 기본(unsettledDays=0)은 어제까지 정산한 상태다.
	// 손 계산(SC-004): 지민 1일, 서연 0일, 도윤 6일, 시연자 3일(그중 11-24는 반려), 하준 2일 빠짐(그중 11-20은 승인된 면제라
	// 벌금 대상이 아님). 하루 1,000원, 상한 5,000원. 도윤은 6,000원이 상한 5,000원에서 멈춘다.
	@Test
	void 기본값이면_어제까지_정산되어_벌금과_상한_도달이_손_계산과_같다() throws Exception {
		String seed = seed();
		String board = board(login("demo"), groupId(seed));

		assertThat(JsonPath.<List<String>>read(board, "$.fines[*].displayName")).containsExactly("지민", "서연", "도윤",
				"시연자", "하준");
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].rawFine")).containsExactly(1000, 0, 6000, 3000,
				1000);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(1000, 0, 5000, 3000,
				1000);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.fines[*].capReached")).containsExactly(false, false, true,
				false, false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(10000);
		assertThat(JsonPath.<List<Object>>read(board, "$.ledger")).hasSize(11);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.ledger[*].cancelled")).containsOnly(false);
		assertThat(fineRepository.count()).isEqualTo(11);
		assertThat(betGroupRepository.findById(groupId(seed)).orElseThrow().getLastSettledDate())
			.isEqualTo(LocalDate.of(2026, 11, 25));
		// 정산 내역은 미인증 칸 10개와 반려 칸 1개에 하나씩 맞는다(오늘 칸은 아직 벌금 없음, 면제 칸은 벌금 없음).
		assertThat(JsonPath.<List<String>>read(board,
				"$.rows[*].days[?(@.status == 'MISSED' && @.date != '2026-11-26')].date")).hasSize(10);
		assertThat(JsonPath.<List<String>>read(board, "$.rows[*].days[?(@.status == 'EXEMPT')].date")).hasSize(1);
		assertThat(JsonPath.<List<String>>read(board, "$.rows[*].days[?(@.status == 'REJECTED')].date")).hasSize(1);
	}

	@Test
	void 순위는_인증한_날_수_다음에_벌금이_적은_순이다() throws Exception {
		long groupId = groupId(seed());
		String board = board(login("demo"), groupId);

		assertThat(JsonPath.<List<String>>read(board, "$.ranking[*].displayName")).containsExactly("서연", "지민",
				"시연자", "도윤", "하준");
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].certifiedDays")).containsExactly(14, 14, 11, 8,
				6);
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].totalFine")).containsExactly(0, 1000, 3000,
				5000, 1000);
	}

	@Test
	void 시연자의_폰_화면_누적_벌금은_현황판의_시연자_벌금과_같다() throws Exception {
		long groupId = groupId(seed());
		MockHttpSession presenter = login("demo");

		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(presenter))
			.andExpect(jsonPath("$.myTotalFine").value(3000));
		MockHttpSession doyun = login("demo3");
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(doyun))
			.andExpect(jsonPath("$.myTotalFine").value(5000));
	}

	// unsettledDays=3: 최근 3일(오늘-3 ~ 어제)을 정산하지 않은 상태. 오늘-4(11-22)까지만 정산했다.
	// 손 계산: 지민 1일, 서연 0일, 도윤 4일, 시연자 2일, 하준 0일(11-20은 면제) → 상한에 닿은 사람이 아직 없다.
	@Test
	void unsettledDays를_주면_최근_며칠을_정산하지_않은_채로_만든다() throws Exception {
		String seed = mockMvc.perform(post("/api/admin/demo-seed").param("unsettledDays", "3").header("X-Admin-Key", KEY))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
		long groupId = groupId(seed);
		MockHttpSession presenter = login("demo");
		String board = board(presenter, groupId);

		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].rawFine")).containsExactly(1000, 0, 4000, 2000,
				0);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(1000, 0, 4000, 2000,
				0);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.fines[*].capReached")).containsOnly(false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(7000);
		assertThat(JsonPath.<List<Object>>read(board, "$.ledger")).hasSize(7);
		assertThat(betGroupRepository.findById(groupId).orElseThrow().getLastSettledDate())
			.isEqualTo(LocalDate.of(2026, 11, 22));

		// quickstart 9·15: 날짜별로 정산하면 벌금이 붙고, 도윤은 5,000원에서 멈춘다. 같은 날짜를 두 번 불러도 그대로다.
		// 11-24에는 하준(미인증)과 시연자(반려) 두 건이 붙는다.
		settle("2026-11-23").andExpect(jsonPath("$.finesCreated").value(1));
		settle("2026-11-23").andExpect(jsonPath("$.finesCreated").value(0));
		board = board(presenter, groupId);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(1000, 0, 5000, 2000,
				0);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.fines[*].capReached")).containsExactly(false, false, true,
				false, false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(8000);

		settle("2026-11-24").andExpect(jsonPath("$.finesCreated").value(2));
		settle("2026-11-25").andExpect(jsonPath("$.finesCreated").value(1));
		board = board(presenter, groupId);
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[?(@.date == '2026-11-24')].reason"))
			.containsExactlyInAnyOrder("MISSED", "REJECTED");
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].rawFine")).containsExactly(1000, 0, 6000, 3000,
				1000);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(1000, 0, 5000, 3000,
				1000);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(10000);
		assertThat(JsonPath.<List<Object>>read(board, "$.ledger")).hasSize(11);
	}

	@Test
	void unsettledDays가_0_5_밖이거나_숫자가_아니면_400이다() throws Exception {
		for (String value : List.of("6", "-1", "abc")) {
			mockMvc.perform(post("/api/admin/demo-seed").param("unsettledDays", value).header("X-Admin-Key", KEY))
				.andExpect(status().isBadRequest())
				.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		}
		assertThat(userRepository.count()).isZero();
	}

	@Test
	void unsettledDays가_5이면_오늘_6일_전까지_정산한다() throws Exception {
		String seed = mockMvc.perform(post("/api/admin/demo-seed").param("unsettledDays", "5").header("X-Admin-Key", KEY))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();

		assertThat(betGroupRepository.findById(groupId(seed)).orElseThrow().getLastSettledDate())
			.isEqualTo(LocalDate.of(2026, 11, 20));
	}

	private org.springframework.test.web.servlet.ResultActions settle(String date) throws Exception {
		return mockMvc.perform(post("/api/admin/settle").param("date", date).header("X-Admin-Key", KEY))
			.andExpect(status().isOk());
	}

	@Test
	void 인증은_각자의_벌금_대상_기간_안의_지난날과_오늘에만_있고_하루에_하나다() throws Exception {
		seed();

		List<Object[]> rows = transactionTemplate.execute(status -> certificationRepository.findAll()
			.stream()
			.map(c -> new Object[] { c.getMembership().getId(), c.getCertDate(),
					c.getMembership().getGroup().getStartDate(), c.getMembership().getJoinedDate(), c.getUploadedAt(),
					c.getMembership().getJoinedAt() })
			.toList());
		assertThat(rows).isNotEmpty();
		Set<String> perDay = new HashSet<>();
		LocalDateTime now = LocalDateTime.now(clock);
		for (Object[] r : rows) {
			LocalDate date = (LocalDate) r[1];
			LocalDate start = (LocalDate) r[2];
			LocalDate joinedDate = (LocalDate) r[3];
			LocalDateTime uploadedAt = (LocalDateTime) r[4];
			LocalDateTime joinedAt = (LocalDateTime) r[5];
			assertThat(date).isAfterOrEqualTo(start).isAfterOrEqualTo(joinedDate).isBeforeOrEqualTo(TODAY);
			assertThat(uploadedAt.toLocalDate()).isEqualTo(date);
			assertThat(uploadedAt).isAfter(joinedAt).isBeforeOrEqualTo(now);
			assertThat(perDay.add(r[0] + "/" + date)).as("하루에 인증 하나").isTrue();
		}
	}

	@Test
	void 인증된_칸의_견본_사진을_받을_수_있고_서로_다른_그림이_여러_장이다() throws Exception {
		String seed = seed();
		MockHttpSession presenter = login("demo");
		String board = board(presenter, groupId(seed));

		List<Integer> certIds = JsonPath.read(board, "$.rows[*].days[?(@.status == 'CERTIFIED')].certificationId");
		assertThat(certIds).hasSize((int) certificationRepository.findAll()
			.stream()
			.filter(c -> c.getStatus() == CertificationStatus.APPROVED)
			.count());
		Set<String> distinct = new HashSet<>();
		for (Integer certId : certIds) {
			byte[] photo = mockMvc.perform(get("/api/certifications/{id}/photo", certId).session(presenter))
				.andExpect(status().isOk())
				.andExpect(org.springframework.test.web.servlet.result.MockMvcResultMatchers.content()
					.contentType("image/png"))
				.andReturn()
				.getResponse()
				.getContentAsByteArray();
			distinct.add(Arrays.toString(Arrays.copyOf(photo, Math.min(photo.length, 4096))) + photo.length);
		}
		assertThat(distinct).hasSizeGreaterThanOrEqualTo(4);
		// 인증마다(반려된 것 포함) 사진 저장 폴더에 파일이 하나씩 있다.
		assertThat(photoFileCount()).isEqualTo(certificationRepository.count());
	}

	@Test
	void 두_번_실행해도_같은_상태가_된다() throws Exception {
		String first = seed();
		long firstGroupId = groupId(first);
		String firstBoard = board(login("demo"), firstGroupId);
		long users = userRepository.count();
		long groups = betGroupRepository.count();
		long memberships = membershipRepository.count();
		long certifications = certificationRepository.count();
		long exemptions = exemptionRepository.count();
		long files = photoFileCount();

		String second = seed();
		long secondGroupId = groupId(second);
		String secondBoard = board(login("demo"), secondGroupId);

		assertThat(userRepository.count()).isEqualTo(users);
		assertThat(betGroupRepository.count()).isEqualTo(groups).isEqualTo(1);
		assertThat(membershipRepository.count()).isEqualTo(memberships);
		assertThat(certificationRepository.count()).isEqualTo(certifications);
		assertThat(exemptionRepository.count()).isEqualTo(exemptions).isEqualTo(1);
		assertThat(photoFileCount()).isEqualTo(files);
		assertThat(betGroupRepository.existsById(firstGroupId)).isFalse();

		assertThat(JsonPath.<Object>read(second, "$.accounts")).isEqualTo(JsonPath.read(first, "$.accounts"));
		for (String path : List.of("$.dates", "$.rows[*].displayName", "$.rows[*].role", "$.rows[*].days[*].status",
				"$.ranking[*].displayName", "$.ranking[*].certifiedDays", "$.group.members[*].joinedDate",
				"$.group.goal", "$.fund")) {
			assertThat(JsonPath.<Object>read(secondBoard, path)).as(path).isEqualTo(JsonPath.read(firstBoard, path));
		}
	}

	@Test
	void 다시_실행하면_시연_계정이_만든_그룹과_다른_사람의_참여도_지우고_처음_상태로_돌아간다() throws Exception {
		String first = seed();
		// 시연 중에 생긴 변화: 시연자가 인증을 올리고 새 그룹을 만들고, 다른 사람이 시연 그룹에 참여한다.
		MockHttpSession presenter = login("demo");
		com.jaksim.support.ApiSteps.uploadJpeg(mockMvc, presenter, groupId(first)).andExpect(status().isCreated());
		long presenterGroup = id(createGroup(mockMvc, presenter, "시연자 그룹", "2026-11-26", "2026-11-30", 500, null));
		MockHttpSession stranger = signup(mockMvc, "stranger01", "손님");
		join(mockMvc, stranger, JsonPath.read(first, "$.inviteCode"));
		mockMvc.perform(post("/api/groups/{groupId}/exemptions", groupId(first)).session(presenter)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"date\":\"2026-11-27\",\"reason\":\"병원 진료\"}")).andExpect(status().isCreated());
		long certsAfterSeed = certificationRepository.count() - 1;

		seed();

		assertThat(betGroupRepository.existsById(presenterGroup)).isFalse();
		assertThat(betGroupRepository.count()).isEqualTo(1);
		assertThat(membershipRepository.count()).isEqualTo(5);
		assertThat(certificationRepository.count()).isEqualTo(certsAfterSeed);
		assertThat(exemptionRepository.count()).isEqualTo(1);
		// 시연 계정이 아닌 사용자는 지우지 않는다.
		assertThat(userRepository.findByLoginId("stranger01")).isPresent();
		assertThat(photoFileCount()).isEqualTo(certificationRepository.count());
	}

	@Test
	void 기존_시연_계정의_비밀번호가_달라도_다시_만들면_지금의_비밀번호로_로그인된다() throws Exception {
		seed();
		// 같은 아이디의 계정이 다른 비밀번호로 이미 있는 경우(예: 누군가 먼저 가입함).
		cleanUp();
		signup(mockMvc, "demo", "먼저가입");

		seed();

		login("demo");
		assertThat(userRepository.findByLoginId("demo").orElseThrow().getDisplayName()).isNotEqualTo("먼저가입");
	}

}
