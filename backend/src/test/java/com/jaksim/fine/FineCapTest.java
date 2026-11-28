package com.jaksim.fine;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.groupJson;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.support.TransactionTemplate;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 벌금 상한(spec.md US7 시나리오 1~5와 Edge Case, FR-006, FR-032, FR-033, data-model.md {@code bet_group.fine_cap},
 * "누적 벌금, 공동 기금, 순위"). 그룹 만들기·인증·정산·현황판·폰 화면을 실제로 거쳐 확인한다.
 * 상한 계산 자체(FineTotals)는 FineTotalsTest가 맡는다.
 * 시나리오 6(면제 승인으로 벌금이 취소될 때)은 면제 기능(US8)의 ExemptionTest가 맡는다.
 *
 * <pre>
 * 그룹 기간 2026-11-23 ~ 2026-11-29, 하루 벌금 1,000원. 상한은 테스트마다 정한다.
 * 앨리스가 방장, 밥은 구성원(둘 다 11-23 참여). 현황판 fines 순서: 0 앨리스, 1 밥.
 * 앨리스는 날마다 인증하고(벌금 0원), 밥은 인증하지 않는다.
 * </pre>
 *
 * 시계는 테스트마다 고정한다. 정산은 SettlementService를 직접 부른다(자동 정산은 테스트에서 꺼져 있다).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class FineCapTest {

	static final LocalDate D23 = LocalDate.of(2026, 11, 23);
	static final LocalDate D24 = LocalDate.of(2026, 11, 24);
	static final LocalDate D25 = LocalDate.of(2026, 11, 25);
	static final LocalDate D26 = LocalDate.of(2026, 11, 26);
	static final String KOREAN = ".*[가-힣].*";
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
	SettlementService settlementService;

	@Autowired
	FineReconciler fineReconciler;

	@Autowired
	TransactionTemplate transactionTemplate;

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

	MockHttpSession alice;
	MockHttpSession bob;
	long groupId;
	long bobId;

	@BeforeEach
	void setUp() throws Exception {
		cleanUp();
		clock.set(D23.atTime(8, 0));
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
	}

	@AfterEach
	void cleanUp() throws IOException {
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

	// ==== spec.md US7 수용 시나리오 ====

	// 시나리오 1: 상한을 입력하면 저장되고 그룹 정보(그룹 상세, 현황판)에 나온다. 하루 벌금으로 나누어떨어지지 않아도 된다.
	@Test
	void 시나리오1_상한을_입력하면_저장되고_그룹_정보와_현황판에_나온다() throws Exception {
		String created = createGroup(mockMvc, alice, "매일 운동", "2026-11-23", "2026-11-29", 1000, 2500);
		assertThat(JsonPath.<Integer>read(created, "$.fineCap")).isEqualTo(2500);
		long id = id(created);
		join(mockMvc, bob, inviteCode(created));

		assertThat(betGroupRepository.findById(id).orElseThrow().getFineCap()).isEqualTo(2500);
		mockMvc.perform(get("/api/groups/{groupId}", id).session(bob))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.dailyFine").value(1000))
			.andExpect(jsonPath("$.fineCap").value(2500));
		mockMvc.perform(get("/api/groups/{groupId}/board", id).session(bob))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.group.fineCap").value(2500));
	}

	// 시나리오 2: 상한을 비워 두면(null이거나 칸이 없으면) 상한 없는 그룹이고, 벌금이 상한 없이 쌓인다.
	@Test
	void 시나리오2_상한을_비워_두면_상한_없는_그룹이고_누적_벌금이_합_그대로_쌓인다() throws Exception {
		mockMvc.perform(post("/api/groups").session(alice)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"goal\":\"칸 없음\",\"startDate\":\"2026-11-23\",\"endDate\":\"2026-11-29\",\"dailyFine\":1000}"))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.fineCap").value(nullValue()));

		setUpGroup(null);
		bobMissesThrough(D25);

		mockMvc.perform(get("/api/groups/{groupId}", groupId).session(bob))
			.andExpect(jsonPath("$.fineCap").value(nullValue()));
		String board = board(alice);
		assertThat(JsonPath.<Object>read(board, "$.group.fineCap")).isNull();
		assertThat(bobFine(board)).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 3000)
			.containsEntry("capReached", false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(3000);
		assertThat(myTotalFine(bob)).isEqualTo(3000);
	}

	// 시나리오 3, Independent Test: 하루 1,000원, 상한 2,000원에서 사흘을 빠져도 누적 벌금은 2,000원.
	// 상한에 닿은 뒤에도 벌금 기록은 날마다 하루 벌금으로 남는다(FR-032).
	@Test
	void 시나리오3_상한과_같은_누적_벌금은_또_빠져도_늘지_않고_기록은_날마다_남는다() throws Exception {
		setUpGroup(2000);
		bobMissesThrough(D24);
		String atCap = board(alice);
		assertThat(bobFine(atCap)).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);

		bobMissesThrough(D26);

		String board = board(alice);
		assertThat(bobFine(board)).containsEntry("rawFine", 4000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(2000);
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[*].date")).containsExactly("2026-11-26", "2026-11-25",
				"2026-11-24", "2026-11-23");
		assertThat(JsonPath.<List<Integer>>read(board, "$.ledger[*].membershipId")).containsOnly((int) bobId);
		assertThat(JsonPath.<List<Integer>>read(board, "$.ledger[*].amount")).containsExactly(1000, 1000, 1000, 1000);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.ledger[*].cancelled")).containsOnly(false);
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].totalFine")).containsExactly(0, 2000);
		assertThat(myTotalFine(bob)).isEqualTo(2000);
	}

	// 시나리오 4: 상한 2,500원은 하루 벌금으로 나누어떨어지지 않는다. 2,000원(500원 모자람)에서 하루를 더 빠지면
	// 2,500원까지만 는다.
	@Test
	void 시나리오4_상한에_하루_벌금보다_적게_모자랄_때_하루를_빠지면_상한까지만_는다() throws Exception {
		setUpGroup(2500);
		bobMissesThrough(D24);
		String before = board(alice);
		assertThat(bobFine(before)).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", false);
		assertThat(myTotalFine(bob)).isEqualTo(2000);

		bobMissesThrough(D25);

		String board = board(alice);
		assertThat(bobFine(board)).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 2500)
			.containsEntry("capReached", true);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(2500);
		assertThat(JsonPath.<List<Integer>>read(board, "$.ledger[*].amount")).containsExactly(1000, 1000, 1000);
		assertThat(myTotalFine(bob)).isEqualTo(2500);
	}

	// 시나리오 5, FR-033: 현황판은 상한에 닿은 사람만 상한 도달로 표시한다(누구나 같은 값을 본다).
	@Test
	void 시나리오5_현황판은_상한에_닿은_사람만_상한_도달로_표시한다() throws Exception {
		setUpGroup(2000);
		bobMissesThrough(D24);

		for (MockHttpSession viewer : List.of(alice, bob)) {
			String board = board(viewer);
			assertThat(JsonPath.<List<String>>read(board, "$.fines[*].displayName")).containsExactly("앨리스", "밥");
			assertThat(JsonPath.<List<Boolean>>read(board, "$.fines[*].capReached")).containsExactly(false, true);
			assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(0, 2000);
		}
	}

	// ==== 벌금 취소 뒤 다시 계산 (FR-032) ====

	/**
	 * 상한 위에 있던 사람의 벌금 하나가 취소되어 합이 상한 아래로 내려오면 누적 벌금은 합 그대로이고 상한 도달이 풀린다.
	 * 다시 빠지면 상한까지 다시 오른다.
	 * 벌금을 취소하는 API(면제 승인)는 US8에서 생기므로, 그 API가 부를 FineReconciler를 그룹 행 잠금 뒤에
	 * "승인된 면제 있음"으로 직접 불러 취소를 일으킨다.
	 */
	@Test
	void 벌금이_취소되어_상한_아래로_내려오면_합_그대로이고_상한_도달이_풀린다() throws Exception {
		setUpGroup(2500);
		bobMissesThrough(D25);
		assertThat(bobFine(board(alice))).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 2500)
			.containsEntry("capReached", true);

		clock.set(D26.atTime(9, 0));
		assertThat(cancelFine(bobId, D24)).isEqualTo(FineReconciler.Outcome.CANCELLED);

		String board = board(alice);
		assertThat(bobFine(board)).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(2000);
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[*].date")).containsExactly("2026-11-25", "2026-11-24",
				"2026-11-23");
		assertThat(JsonPath.<List<Boolean>>read(board, "$.ledger[*].cancelled")).containsExactly(false, true, false);
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].totalFine")).containsExactly(0, 2000);
		assertThat(myTotalFine(bob)).isEqualTo(2000);

		bobMissesThrough(D26);

		String again = board(alice);
		assertThat(bobFine(again)).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 2500)
			.containsEntry("capReached", true);
		assertThat(myTotalFine(bob)).isEqualTo(2500);
	}

	// ==== 그룹 만들기 입력 규칙 (FR-006, data-model.md bet_group.fine_cap: 있으면 daily_fine 이상) ====

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
			"상한이 하루 벌금보다 1원 작음 | 1000 | 999",
			"상한이 하루 벌금의 절반      | 1000 | 500",
			"상한 0                       | 1000 | 0",
			"상한 음수                    | 1000 | -1000",
	})
	void 상한이_하루_벌금보다_작거나_0_이하이면_400이고_그룹이_생기지_않는다(String caseName, int dailyFine, int fineCap)
			throws Exception {
		mockMvc.perform(post("/api/groups").session(alice)
			.contentType(MediaType.APPLICATION_JSON)
			.content(groupJson("매일 운동", "2026-11-23", "2026-11-29", dailyFine, fineCap)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
		assertThat(betGroupRepository.count()).isZero();
	}

	// 상한이 하루 벌금과 같으면 만들 수 있고, 하루만 빠져도 상한에 닿으며 그 뒤로는 늘지 않는다.
	@Test
	void 상한이_하루_벌금과_같으면_만들어지고_하루만_빠져도_상한_도달이다() throws Exception {
		setUpGroup(1000);
		mockMvc.perform(get("/api/groups/{groupId}", groupId).session(alice))
			.andExpect(jsonPath("$.fineCap").value(1000));

		bobMissesThrough(D23);
		assertThat(bobFine(board(alice))).containsEntry("rawFine", 1000)
			.containsEntry("totalFine", 1000)
			.containsEntry("capReached", true);

		bobMissesThrough(D24);
		assertThat(bobFine(board(alice))).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 1000)
			.containsEntry("capReached", true);
		assertThat(myTotalFine(bob)).isEqualTo(1000);
	}

	// ==== 도우미 ====

	/** 11-23 08:00에 앨리스가 그룹을 만들고 08:10에 밥이 참여한다. */
	private void setUpGroup(Integer fineCap) throws Exception {
		clock.set(D23.atTime(8, 0));
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-23", "2026-11-29", 1000, fineCap);
		groupId = id(group);
		clock.set(D23.atTime(8, 10));
		String joined = join(mockMvc, bob, inviteCode(group));
		bobId = ((Number) JsonPath.read(joined, "$.members[1].membershipId")).longValue();
	}

	/**
	 * 아직 정산하지 않은 날부터 lastMissed까지 날마다 앨리스만 인증하고, lastMissed 다음 날 자정 직후(00:00:05)에
	 * 어제까지 정산한다. 밥은 그 날들을 모두 빠진다.
	 */
	private void bobMissesThrough(LocalDate lastMissed) throws Exception {
		LocalDate settled = betGroupRepository.findById(groupId).orElseThrow().getLastSettledDate();
		LocalDate from = settled == null ? D23 : settled.plusDays(1);
		for (LocalDate date = from; !date.isAfter(lastMissed); date = date.plusDays(1)) {
			clock.set(date.atTime(12, 0));
			uploadJpeg(mockMvc, alice, groupId).andExpect(status().isCreated());
		}
		clock.set(lastMissed.plusDays(1).atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
	}

	/** 면제 승인(US8)이 할 일: 그룹 행을 잠근 뒤 그날을 "승인된 면제 있음"으로 맞춘다. */
	private FineReconciler.Outcome cancelFine(long membershipId, LocalDate date) {
		return transactionTemplate.execute(status -> {
			betGroupRepository.findByIdForUpdate(groupId).orElseThrow();
			return fineReconciler.reconcile(membershipRepository.findById(membershipId).orElseThrow(), date, true);
		});
	}

	private String board(MockHttpSession session) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/board", groupId).session(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private static Map<String, Object> bobFine(String board) {
		Map<String, Object> fine = JsonPath.read(board, "$.fines[1]");
		assertThat(fine).containsEntry("displayName", "밥");
		return fine;
	}

	private int myTotalFine(MockHttpSession session) throws Exception {
		return JsonPath.read(today(session).andExpect(status().isOk()).andReturn().getResponse().getContentAsString(),
				"$.myTotalFine");
	}

	private ResultActions today(MockHttpSession session) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(session));
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-cap-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
