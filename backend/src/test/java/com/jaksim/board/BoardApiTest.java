package com.jaksim.board;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.fine.Fine;
import com.jaksim.fine.FineReason;
import com.jaksim.fine.FineRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * PC 현황판 (contracts/api.md "PC 현황판", spec.md US3, FR-016~FR-020).
 *
 * <pre>
 * 그룹 기간 2026-11-23 ~ 2026-11-29, 하루 벌금 1,000원, 상한 1,500원. 오늘 = 2026-11-26.
 * 앨리스(방장)와 밥은 11-23에, 캐럴은 11-25에 참여했다. 데이브는 남이다.
 *          11-23  11-24  11-25  11-26(오늘)  11-27~
 *   앨리스  인증    -      인증    -           아직
 *   밥      인증    -      -      인증         아직
 *   캐럴    대상아님 대상아님 인증    인증         아직
 * 세 사람 모두 인증한 날 수가 2일이다.
 * </pre>
 *
 * 벌금 기록은 정산(US4)이 만들므로, 여기서는 벌금 행을 직접 넣어 합산과 표시를 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class BoardApiTest {

	static final LocalDate START = LocalDate.of(2026, 11, 23);
	static final LocalDate TODAY = LocalDate.of(2026, 11, 26);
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
	JdbcTemplate jdbcTemplate;

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession carol;
	MockHttpSession dave;
	long groupId;
	long aliceId;
	long bobId;
	long carolId;
	long aliceCert1123;
	long bobCert1123;
	long aliceCert1125;
	long carolCert1125;
	long bobCert1126;
	long carolCert1126;

	@BeforeEach
	void setUp() throws Exception {
		clock.set(START.atTime(9, 0));
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		carol = signup(mockMvc, "carol01", "캐럴");
		dave = signup(mockMvc, "dave01", "데이브");
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-23", "2026-11-29", 1000, 1500);
		groupId = id(group);
		clock.set(START.atTime(9, 10));
		join(mockMvc, bob, inviteCode(group));

		clock.set(START.atTime(12, 0));
		aliceCert1123 = upload(alice);
		bobCert1123 = upload(bob);

		clock.set(LocalDate.of(2026, 11, 25).atTime(8, 0));
		String joined = join(mockMvc, carol, inviteCode(group));
		aliceId = membershipId(joined, 0);
		bobId = membershipId(joined, 1);
		carolId = membershipId(joined, 2);
		clock.set(LocalDate.of(2026, 11, 25).atTime(12, 0));
		aliceCert1125 = upload(alice);
		carolCert1125 = upload(carol);

		clock.setToday(TODAY);
		bobCert1126 = upload(bob);
		carolCert1126 = upload(carol);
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

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private long upload(MockHttpSession session) throws Exception {
		return id(uploadJpeg(mockMvc, session, groupId).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString());
	}

	private static long membershipId(String groupDetail, int index) {
		return ((Number) JsonPath.read(groupDetail, "$.members[%d].membershipId".formatted(index))).longValue();
	}

	private ResultActions board(MockHttpSession session, long groupId) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/board", groupId).session(session));
	}

	private String boardJson(MockHttpSession session) throws Exception {
		return board(session, groupId).andExpect(status().isOk()).andReturn().getResponse().getContentAsString();
	}

	private void addFine(long membershipId, String date, FineReason reason, boolean cancelled) {
		Fine fine = new Fine(membershipRepository.findById(membershipId).orElseThrow(), LocalDate.parse(date), 1000,
				reason, LocalDateTime.parse(date + "T00:00:05").plusDays(1));
		if (cancelled) {
			fine.cancel(TODAY.atTime(10, 0));
		}
		fineRepository.save(fine);
	}

	/** 한 사람의 칸들을 날짜 순서대로 [상태, ...]로 돌려준다. */
	private static List<String> statuses(String json, int row) {
		return JsonPath.read(json, "$.rows[%d].days[*].status".formatted(row));
	}

	private static Map<String, Object> day(String json, int row, int index) {
		return JsonPath.read(json, "$.rows[%d].days[%d]".formatted(row, index));
	}

	@Test
	void 그룹_상세와_오늘_날짜가_담긴다() throws Exception {
		board(bob, groupId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.today").value("2026-11-26"))
			.andExpect(jsonPath("$.group.id").value(groupId))
			.andExpect(jsonPath("$.group.goal").value("매일 운동"))
			.andExpect(jsonPath("$.group.phase").value("ACTIVE"))
			.andExpect(jsonPath("$.group.myRole").value("MEMBER"))
			.andExpect(jsonPath("$.group.memberCount").value(3))
			.andExpect(jsonPath("$.group.dailyFine").value(1000))
			.andExpect(jsonPath("$.group.fineCap").value(1500))
			.andExpect(jsonPath("$.group.inviteCode").isString())
			.andExpect(jsonPath("$.group.members", hasSize(3)));
	}

	@Test
	void dates는_시작일부터_종료일까지_하루씩이다() throws Exception {
		board(alice, groupId).andExpect(jsonPath("$.dates").value(contains("2026-11-23", "2026-11-24", "2026-11-25",
				"2026-11-26", "2026-11-27", "2026-11-28", "2026-11-29")));
	}

	// US3 시나리오 1, FR-016: 구성원별·날짜별 상태.
	@Test
	void 줄은_참여한_순이고_칸마다_날짜와_상태가_있다() throws Exception {
		String json = boardJson(alice);

		assertThat(JsonPath.<List<Integer>>read(json, "$.rows[*].membershipId"))
			.containsExactly((int) aliceId, (int) bobId, (int) carolId);
		assertThat(JsonPath.<List<String>>read(json, "$.rows[*].displayName")).containsExactly("앨리스", "밥", "캐럴");
		assertThat(JsonPath.<List<String>>read(json, "$.rows[*].role")).containsExactly("OWNER", "MEMBER", "MEMBER");
		assertThat(JsonPath.<List<String>>read(json, "$.rows[0].days[*].date")).containsExactly("2026-11-23",
				"2026-11-24", "2026-11-25", "2026-11-26", "2026-11-27", "2026-11-28", "2026-11-29");

		assertThat(statuses(json, 0)).containsExactly("CERTIFIED", "MISSED", "CERTIFIED", "MISSED", "FUTURE",
				"FUTURE", "FUTURE");
		assertThat(statuses(json, 1)).containsExactly("CERTIFIED", "MISSED", "MISSED", "CERTIFIED", "FUTURE",
				"FUTURE", "FUTURE");
		// 기간 중 참여자: 참여하기 전의 날짜는 대상 아님.
		assertThat(statuses(json, 2)).containsExactly("NOT_APPLICABLE", "NOT_APPLICABLE", "CERTIFIED", "CERTIFIED",
				"FUTURE", "FUTURE", "FUTURE");
	}

	// US3 시나리오 5, FR-020: 인증된 칸에서 사진을 볼 수 있도록 인증 id를 준다.
	@Test
	void certificationId는_인증된_칸에만_담기고_다른_칸은_null이다() throws Exception {
		String json = boardJson(bob);

		assertThat(day(json, 0, 0)).containsEntry("certificationId", (int) aliceCert1123);
		assertThat(day(json, 0, 2)).containsEntry("certificationId", (int) aliceCert1125);
		assertThat(day(json, 1, 0)).containsEntry("certificationId", (int) bobCert1123);
		assertThat(day(json, 1, 3)).containsEntry("certificationId", (int) bobCert1126);
		assertThat(day(json, 2, 2)).containsEntry("certificationId", (int) carolCert1125);
		assertThat(day(json, 2, 3)).containsEntry("certificationId", (int) carolCert1126);

		// 미인증(지난날·오늘), 대상 아님, 아직 오지 않은 날은 필드가 null로 있다.
		assertThat(day(json, 0, 1)).containsEntry("certificationId", null);
		assertThat(day(json, 0, 3)).containsEntry("certificationId", null);
		assertThat(day(json, 2, 0)).containsEntry("certificationId", null);
		assertThat(day(json, 0, 4)).containsEntry("certificationId", null);
	}

	@Test
	void 인증된_칸의_인증_id로_사진을_받을_수_있다() throws Exception {
		String json = boardJson(bob);
		Number certId = (Number) day(json, 2, 2).get("certificationId");

		mockMvc.perform(get("/api/certifications/{id}/photo", certId.longValue()).session(bob))
			.andExpect(status().isOk());
	}

	// FR-016: 인정된 인증 없이 반려된 인증만 있는 날은 "반려". 여기서는 DB에서 직접 상태를 바꾼다(반려 API는 RejectionTest).
	// contracts/api.md: REJECTED 칸의 인증 id는 방장(앨리스)에게만 담고, 다른 사람에게는 null이다.
	@Test
	void 반려된_인증만_있는_날은_REJECTED이고_인증_id는_방장에게만_담기며_인증한_날로_세지_않는다() throws Exception {
		jdbcTemplate.update("update certification set status = 'REJECTED', rejected_at = ? where id = ?",
				TODAY.atTime(11, 0), bobCert1123);

		String json = boardJson(alice);

		assertThat(day(json, 1, 0)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", (int) bobCert1123);
		assertThat(day(boardJson(carol), 1, 0)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", null);
		assertThat(JsonPath.<List<Integer>>read(json, "$.ranking[?(@.membershipId == %d)].certifiedDays"
			.formatted(bobId))).containsExactly(1);
	}

	// contracts/api.md: days[].uploadedAt은 certificationId가 가리키는 인증을 올린 시각(ISO 8601, +09:00)이다.
	@Test
	void uploadedAt은_인증된_칸에_그_인증을_올린_시각이_한국_시간으로_담긴다() throws Exception {
		clock.set(LocalDate.of(2026, 11, 27).atTime(14, 31, 7));
		long carolCert1127 = upload(carol);

		String json = boardJson(bob);

		assertThat(day(json, 2, 4)).containsEntry("status", "CERTIFIED")
			.containsEntry("certificationId", (int) carolCert1127)
			.containsEntry("uploadedAt", "2026-11-27T14:31:07+09:00");
		assertThat(day(json, 0, 0)).containsEntry("certificationId", (int) aliceCert1123)
			.containsEntry("uploadedAt", "2026-11-23T12:00:00+09:00");
		assertThat(day(json, 1, 3)).containsEntry("certificationId", (int) bobCert1126)
			.containsEntry("uploadedAt", "2026-11-26T12:00:00+09:00");
	}

	@Test
	void uploadedAt은_인증_id가_없는_칸에서_null로_있다() throws Exception {
		String json = boardJson(bob);

		// 미인증(지난날·오늘), 대상 아님, 아직 오지 않은 날.
		assertThat(day(json, 0, 1)).containsEntry("certificationId", null).containsEntry("uploadedAt", null);
		assertThat(day(json, 0, 3)).containsEntry("certificationId", null).containsEntry("uploadedAt", null);
		assertThat(day(json, 2, 0)).containsEntry("certificationId", null).containsEntry("uploadedAt", null);
		assertThat(day(json, 0, 4)).containsEntry("certificationId", null).containsEntry("uploadedAt", null);
	}

	@Test
	void REJECTED_칸의_uploadedAt은_방장에게만_반려된_인증의_올린_시각이고_다른_사람에게는_null이다() throws Exception {
		jdbcTemplate.update("update certification set status = 'REJECTED', rejected_at = ? where id = ?",
				TODAY.atTime(11, 0), bobCert1123);

		assertThat(day(boardJson(alice), 1, 0)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", (int) bobCert1123)
			.containsEntry("uploadedAt", "2026-11-23T12:00:00+09:00");
		assertThat(day(boardJson(carol), 1, 0)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", null)
			.containsEntry("uploadedAt", null);
		assertThat(day(boardJson(bob), 1, 0)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", null)
			.containsEntry("uploadedAt", null);
	}

	// 칸 상태는 폰 화면(today)과 같은 계산(DayStatusCalculator)을 쓴다.
	@Test
	void 오늘_칸의_상태는_today_API의_상태와_같다() throws Exception {
		String board = boardJson(carol);
		String today = mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(carol))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();

		int todayIndex = JsonPath.<List<String>>read(board, "$.dates").indexOf("2026-11-26");
		List<String> boardToday = JsonPath.read(board, "$.rows[*].days[%d].status".formatted(todayIndex));
		List<String> todayApi = JsonPath.read(today, "$.members[*].status");
		assertThat(boardToday).containsExactly("MISSED", "CERTIFIED", "CERTIFIED").isEqualTo(todayApi);
	}

	@Test
	void 시작_전_그룹은_모든_칸이_아직_오지_않은_날이다() throws Exception {
		long upcoming = id(createGroup(mockMvc, alice, "다음 주 독서", "2026-11-30", "2026-12-02", 500, null));

		board(alice, upcoming)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.group.phase").value("UPCOMING"))
			.andExpect(jsonPath("$.dates").value(contains("2026-11-30", "2026-12-01", "2026-12-02")))
			.andExpect(jsonPath("$.rows[0].days[*].status").value(everyItem(is("FUTURE"))));
	}

	@Test
	void 종료된_그룹은_아직_오지_않은_날이_없다() throws Exception {
		clock.setToday(LocalDate.of(2026, 12, 5));

		String json = boardJson(alice);

		assertThat(JsonPath.<String>read(json, "$.group.phase")).isEqualTo("CLOSED");
		assertThat(statuses(json, 0)).containsExactly("CERTIFIED", "MISSED", "CERTIFIED", "MISSED", "MISSED",
				"MISSED", "MISSED");
	}

	// 이 단계에서는 정산(US4)이 없으므로 벌금이 모두 0이다.
	@Test
	void 벌금_기록이_없으면_벌금은_모두_0이고_정산_내역은_비어_있다() throws Exception {
		board(alice, groupId)
			.andExpect(jsonPath("$.fines", hasSize(3)))
			.andExpect(jsonPath("$.fines[*].membershipId").value(contains((int) aliceId, (int) bobId, (int) carolId)))
			.andExpect(jsonPath("$.fines[*].displayName").value(contains("앨리스", "밥", "캐럴")))
			.andExpect(jsonPath("$.fines[*].totalFine").value(everyItem(is(0))))
			.andExpect(jsonPath("$.fines[*].rawFine").value(everyItem(is(0))))
			.andExpect(jsonPath("$.fines[*].capReached").value(everyItem(is(false))))
			.andExpect(jsonPath("$.fund").value(0))
			.andExpect(jsonPath("$.ledger", hasSize(0)));
	}

	// US3 시나리오 2, FR-017: 세 사람 모두 2일 인증, 벌금 0원이면 먼저 참여한 순.
	@Test
	void 인증한_날_수와_벌금이_같으면_먼저_참여한_사람이_위에_온다() throws Exception {
		board(alice, groupId)
			.andExpect(jsonPath("$.ranking", hasSize(3)))
			.andExpect(jsonPath("$.ranking[*].rank").value(contains(1, 2, 3)))
			.andExpect(jsonPath("$.ranking[*].membershipId").value(contains((int) aliceId, (int) bobId, (int) carolId)))
			.andExpect(jsonPath("$.ranking[*].displayName").value(contains("앨리스", "밥", "캐럴")))
			.andExpect(jsonPath("$.ranking[*].certifiedDays").value(contains(2, 2, 2)))
			.andExpect(jsonPath("$.ranking[*].totalFine").value(contains(0, 0, 0)));
	}

	@Test
	void 인증한_날이_많은_사람이_순위의_맨_위에_온다() throws Exception {
		clock.setToday(LocalDate.of(2026, 11, 27));
		upload(carol);

		board(alice, groupId)
			.andExpect(jsonPath("$.ranking[0].displayName").value("캐럴"))
			.andExpect(jsonPath("$.ranking[0].certifiedDays").value(3));
	}

	// US3 시나리오 2·3·4, FR-018·FR-019, US7: 벌금 행이 있으면 합산·상한·공동 기금·내역이 맞게 나온다.
	@Test
	void 벌금_기록이_있으면_상한과_취소를_반영해_합산하고_내역을_최신순으로_보여_준다() throws Exception {
		addFine(aliceId, "2026-11-24", FineReason.MISSED, true);
		addFine(bobId, "2026-11-24", FineReason.MISSED, false);
		addFine(bobId, "2026-11-25", FineReason.REJECTED, false);

		String json = boardJson(carol);

		// 앨리스: 취소된 1,000원은 합에서 빠진다. 밥: 2,000원이 상한 1,500원에서 멈춘다.
		assertThat(JsonPath.<List<Integer>>read(json, "$.fines[*].rawFine")).containsExactly(0, 2000, 0);
		assertThat(JsonPath.<List<Integer>>read(json, "$.fines[*].totalFine")).containsExactly(0, 1500, 0);
		assertThat(JsonPath.<List<Boolean>>read(json, "$.fines[*].capReached")).containsExactly(false, true, false);
		assertThat(JsonPath.<Integer>read(json, "$.fund")).isEqualTo(1500);

		// 인증한 날 수가 같으면 누적 벌금이 적은 사람이 위. 벌금도 같으면 먼저 참여한 순.
		assertThat(JsonPath.<List<String>>read(json, "$.ranking[*].displayName")).containsExactly("앨리스", "캐럴", "밥");
		assertThat(JsonPath.<List<Integer>>read(json, "$.ranking[*].totalFine")).containsExactly(0, 0, 1500);

		// 정산 내역: 최신 날짜부터, 같은 날짜는 나중에 만든 기록부터. 취소된 기록도 남는다.
		assertThat(JsonPath.<List<String>>read(json, "$.ledger[*].date")).containsExactly("2026-11-25", "2026-11-24",
				"2026-11-24");
		assertThat(JsonPath.<List<Integer>>read(json, "$.ledger[*].membershipId")).containsExactly((int) bobId,
				(int) bobId, (int) aliceId);
		assertThat(JsonPath.<List<String>>read(json, "$.ledger[*].displayName")).containsExactly("밥", "밥", "앨리스");
		assertThat(JsonPath.<List<Integer>>read(json, "$.ledger[*].amount")).containsExactly(1000, 1000, 1000);
		assertThat(JsonPath.<List<String>>read(json, "$.ledger[*].reason")).containsExactly("REJECTED", "MISSED",
				"MISSED");
		assertThat(JsonPath.<List<Boolean>>read(json, "$.ledger[*].cancelled")).containsExactly(false, false, true);
		List<Integer> fineIds = JsonPath.read(json, "$.ledger[*].fineId");
		assertThat(fineIds).doesNotContainNull().doesNotHaveDuplicates();
	}

	// contracts/api.md: Today.myTotalFine은 현황판의 내 벌금(totalFine, 상한 적용 뒤)과 같은 값이다.
	@Test
	void 폰_화면의_내_누적_벌금은_현황판의_내_totalFine과_같다() throws Exception {
		addFine(aliceId, "2026-11-24", FineReason.MISSED, true);
		addFine(bobId, "2026-11-24", FineReason.MISSED, false);
		addFine(bobId, "2026-11-25", FineReason.REJECTED, false);
		addFine(carolId, "2026-11-25", FineReason.MISSED, false);

		// 앨리스 0원(취소), 밥 1,500원(2,000원이 상한에서 멈춤), 캐럴 1,000원.
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(alice))
			.andExpect(jsonPath("$.myTotalFine").value(0));
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(bob))
			.andExpect(jsonPath("$.myTotalFine").value(1500));
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(carol))
			.andExpect(jsonPath("$.myTotalFine").value(1000));

		String json = boardJson(bob);
		assertThat(JsonPath.<List<Integer>>read(json, "$.fines[*].totalFine")).containsExactly(0, 1500, 1000);
	}

	@Test
	void 다른_그룹의_벌금은_폰_화면의_내_누적_벌금에_섞이지_않는다() throws Exception {
		clock.setToday(START);
		String other = createGroup(mockMvc, alice, "다른 그룹", "2026-11-23", "2026-11-29", 1000, null);
		addFine(membershipId(other, 0), "2026-11-23", FineReason.MISSED, false);
		clock.setToday(TODAY);

		mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(alice))
			.andExpect(jsonPath("$.myTotalFine").value(0));
		mockMvc.perform(get("/api/groups/{groupId}/today", id(other)).session(alice))
			.andExpect(jsonPath("$.myTotalFine").value(1000));
	}

	@Test
	void 상한이_없는_그룹은_벌금_합_그대로이고_상한_도달이_아니다() throws Exception {
		clock.setToday(START);
		String group = createGroup(mockMvc, dave, "상한 없음", "2026-11-23", "2026-11-29", 1000, null);
		long noCapGroup = id(group);
		long daveId = membershipId(group, 0);
		addFine(daveId, "2026-11-23", FineReason.MISSED, false);
		addFine(daveId, "2026-11-24", FineReason.MISSED, false);
		addFine(daveId, "2026-11-25", FineReason.MISSED, false);
		clock.setToday(TODAY);

		board(dave, noCapGroup)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.group.fineCap").value(org.hamcrest.Matchers.nullValue()))
			.andExpect(jsonPath("$.fines[0].rawFine").value(3000))
			.andExpect(jsonPath("$.fines[0].totalFine").value(3000))
			.andExpect(jsonPath("$.fines[0].capReached").value(false))
			.andExpect(jsonPath("$.fund").value(3000))
			.andExpect(jsonPath("$.ledger", hasSize(3)));
	}

	@Test
	void 다른_그룹의_인증과_벌금은_섞이지_않는다() throws Exception {
		clock.setToday(START);
		String other = createGroup(mockMvc, alice, "다른 그룹", "2026-11-23", "2026-11-29", 1000, null);
		long otherGroupId = id(other);
		long aliceOtherId = membershipId(other, 0);
		addFine(aliceOtherId, "2026-11-23", FineReason.MISSED, false);
		uploadJpeg(mockMvc, alice, otherGroupId).andExpect(status().isCreated());
		clock.setToday(TODAY);

		board(alice, groupId)
			.andExpect(jsonPath("$.fund").value(0))
			.andExpect(jsonPath("$.ledger", hasSize(0)))
			.andExpect(jsonPath("$.ranking[0].certifiedDays").value(2));
	}

	// US3 시나리오 6, FR-010.
	@Test
	void 구성원이_아니면_403이다() throws Exception {
		board(dave, groupId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 로그인하지_않으면_401이다() throws Exception {
		mockMvc.perform(get("/api/groups/{groupId}/board", groupId))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void 없는_그룹은_404다() throws Exception {
		board(alice, 999_999).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

}
