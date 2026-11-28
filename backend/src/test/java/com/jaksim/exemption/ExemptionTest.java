package com.jaksim.exemption;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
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
import java.util.Optional;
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
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.CertificationRepository;
import com.jaksim.fine.Fine;
import com.jaksim.fine.FineReason;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.SettlementService;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 사정 면제(spec.md US8 시나리오 1~7과 Edge Case, US6 시나리오 8, US7 시나리오 6, FR-034~FR-036,
 * contracts/api.md "사정 면제", data-model.md exemption, "벌금 맞추기", "날짜 한 칸의 상태", "할 수 있는 시기").
 *
 * <pre>
 * 그룹 기간 2026-11-23 ~ 2026-11-29(종료 다음 날 11-30까지 처리 가능), 하루 벌금 1,000원, 상한 없음(상한 테스트만 따로).
 * 앨리스가 방장, 밥과 캐럴은 구성원(모두 11-23 참여), 데이브는 남이다.
 * 현황판 줄 순서: 0 앨리스, 1 밥, 2 캐럴. 칸 번호: 0 = 11-23, 1 = 11-24, 2 = 11-25, ..., 6 = 11-29.
 * </pre>
 *
 * 시계는 테스트마다 고정한다. 정산은 SettlementService를 직접 부른다(자동 정산은 테스트에서 꺼져 있다).
 * 실시간 알림(changed)은 GroupChangedPublishTest에서 확인한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class ExemptionTest {

	static final LocalDate D23 = LocalDate.of(2026, 11, 23);
	static final LocalDate D24 = LocalDate.of(2026, 11, 24);
	static final LocalDate D25 = LocalDate.of(2026, 11, 25);
	static final LocalDate D26 = LocalDate.of(2026, 11, 26);
	static final LocalDate D27 = LocalDate.of(2026, 11, 27);
	static final LocalDate END = LocalDate.of(2026, 11, 29);
	static final LocalDate GRACE = LocalDate.of(2026, 11, 30);
	static final LocalDate AFTER_GRACE = LocalDate.of(2026, 12, 1);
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

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession carol;
	MockHttpSession dave;
	long groupId;
	long aliceId;
	long bobId;
	long carolId;

	@BeforeEach
	void setUp() throws Exception {
		cleanUp();
		clock.set(D23.atTime(8, 0));
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		carol = signup(mockMvc, "carol01", "캐럴");
		dave = signup(mockMvc, "dave01", "데이브");
		setUpGroup(null);
	}

	/** 11-23 08:00에 앨리스가 그룹을 만들고, 08:10에 밥, 08:20에 캐럴이 참여한다. */
	private void setUpGroup(Integer fineCap) throws Exception {
		clock.set(D23.atTime(8, 0));
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-23", "2026-11-29", 1000, fineCap);
		groupId = id(group);
		clock.set(D23.atTime(8, 10));
		join(mockMvc, bob, inviteCode(group));
		clock.set(D23.atTime(8, 20));
		String joined = join(mockMvc, carol, inviteCode(group));
		aliceId = membershipId(joined, 0);
		bobId = membershipId(joined, 1);
		carolId = membershipId(joined, 2);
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

	// ==== spec.md US8 수용 시나리오 ====

	// 시나리오 1: 오늘 또는 앞날을 사유와 함께 신청하면 대기(PENDING)로 기록되고 방장에게 보인다.
	@Test
	void 시나리오1_오늘이나_앞날을_신청하면_대기로_기록되고_방장의_목록에_보인다() throws Exception {
		clock.set(D25.atTime(9, 0));

		long todayRequest = id(apply(bob, D25, "병원 진료").andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.membershipId").value(bobId))
			.andExpect(jsonPath("$.displayName").value("밥"))
			.andExpect(jsonPath("$.date").value("2026-11-25"))
			.andExpect(jsonPath("$.reason").value("병원 진료"))
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andExpect(jsonPath("$.createdAt").value("2026-11-25T09:00:00+09:00"))
			.andExpect(jsonPath("$.decidedAt").value(nullValue()))
			.andReturn()
			.getResponse()
			.getContentAsString());
		clock.set(D25.atTime(9, 5));
		long futureRequest = id(apply(bob, END, "출장").andExpect(status().isCreated())
			.andExpect(jsonPath("$.status").value("PENDING"))
			.andReturn()
			.getResponse()
			.getContentAsString());

		String ownerList = list(alice);
		assertThat(JsonPath.<List<Integer>>read(ownerList, "$[*].id")).containsExactly((int) futureRequest,
				(int) todayRequest);
		assertThat(JsonPath.<List<String>>read(ownerList, "$[*].status")).containsOnly("PENDING");
		// 대기 중인 신청은 칸에 면제로 보이지 않는다.
		String board = board(alice);
		assertThat(day(board, 1, 2)).containsEntry("status", "MISSED");
		assertThat(day(board, 1, 6)).containsEntry("status", "FUTURE");
	}

	// 시나리오 2, Independent Test: 승인하면 그날은 면제로 표시되고, 인증 없이 자정이 지나도 벌금이 붙지 않는다.
	@Test
	void 시나리오2_방장이_승인하면_그날은_면제로_표시되고_인증_없이_자정이_지나도_벌금이_없다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D25, "병원 진료");
		clock.set(D25.atTime(10, 0));

		approve(alice, request).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(request))
			.andExpect(jsonPath("$.status").value("APPROVED"))
			.andExpect(jsonPath("$.createdAt").value("2026-11-25T09:00:00+09:00"))
			.andExpect(jsonPath("$.decidedAt").value("2026-11-25T10:00:00+09:00"));

		assertThat(day(board(carol), 1, 2)).containsEntry("status", "EXEMPT").containsEntry("certificationId", null);
		// 면제된 날에도 사진은 올릴 수 있다(Edge Case: 올리면 인증이 면제보다 먼저 보인다).
		today(bob).andExpect(jsonPath("$.my.status").value("EXEMPT")).andExpect(jsonPath("$.canUpload").value(true));
		assertThat(JsonPath.<List<String>>read(todayJson(alice), "$.members[*].status")).containsExactly("MISSED",
				"EXEMPT", "MISSED");

		settleJustAfterMidnight(D26);

		assertThat(fine(bobId, D25)).isEmpty();
		assertThat(fine(carolId, D25)).isPresent();
		assertThat(day(board(carol), 1, 2)).containsEntry("status", "EXEMPT");
		// 첫 정산이라 11-23 ~ 11-25를 한꺼번에 정산한다. 밥은 11-23, 11-24의 2,000원만 붙고 면제된 11-25는 빠진다.
		assertThat(myTotalFine(bob)).isEqualTo(2000);
	}

	// 시나리오 3: 거절하면 그날은 평소처럼 인증이 필요하다. 인증하지 않고 자정이 지나면 벌금이 붙는다.
	@Test
	void 시나리오3_방장이_거절하면_평소처럼_인증이_필요하고_자정이_지나면_벌금이_붙는다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D25, "병원 진료");
		clock.set(D25.atTime(10, 0));

		rejectRequest(alice, request).andExpect(status().isOk())
			.andExpect(jsonPath("$.status").value("REJECTED"))
			.andExpect(jsonPath("$.decidedAt").value("2026-11-25T10:00:00+09:00"));

		assertThat(day(board(alice), 1, 2)).containsEntry("status", "MISSED");
		today(bob).andExpect(jsonPath("$.my.status").value("MISSED")).andExpect(jsonPath("$.canUpload").value(true));

		settleJustAfterMidnight(D26);

		Fine fine = fine(bobId, D25).orElseThrow();
		assertThat(fine.getReason()).isEqualTo(FineReason.MISSED);
		assertThat(fine.getAmount()).isEqualTo(1000);
		assertThat(fine.isCancelled()).isFalse();
	}

	// 시나리오 4: 신청이 대기 중인 채로 자정이 지나고 인증하지 않았으면 벌금이 붙는다.
	@Test
	void 시나리오4_대기_중인_채로_자정이_지나면_벌금이_붙는다() throws Exception {
		clock.set(D25.atTime(9, 0));
		applyOk(bob, D25, "병원 진료");

		settleJustAfterMidnight(D26);

		Fine fine = fine(bobId, D25).orElseThrow();
		assertThat(fine.getReason()).isEqualTo(FineReason.MISSED);
		assertThat(fine.isCancelled()).isFalse();
		assertThat(day(board(alice), 1, 2)).containsEntry("status", "MISSED");
		assertThat(JsonPath.<String>read(list(alice), "$[0].status")).isEqualTo("PENDING");
	}

	// 시나리오 5: 벌금이 붙은 날의 대기 신청을 나중에 승인하면 그날 벌금이 취소되고 누적 벌금이 줄어든다.
	// 공동 기금, 정산 내역(취소 표시), 순위, 폰 화면의 내 누적 벌금이 함께 바뀐다.
	@Test
	void 시나리오5_벌금이_붙은_뒤_승인하면_벌금이_취소되고_누적_벌금_공동_기금_내역_순위가_바뀐다() throws Exception {
		// 앨리스만 이틀 인증한다. 밥과 캐럴은 이틀 빠진다. 캐럴은 11-24에 그날 면제를 신청해 두었다.
		clock.set(D23.atTime(12, 0));
		upload(alice);
		clock.set(D24.atTime(9, 0));
		long request = applyOk(carol, D24, "가족 행사");
		clock.set(D24.atTime(12, 0));
		upload(alice);
		settleJustAfterMidnight(D25);

		String before = board(alice);
		assertThat(JsonPath.<List<Integer>>read(before, "$.fines[*].totalFine")).containsExactly(0, 2000, 2000);
		assertThat(JsonPath.<Integer>read(before, "$.fund")).isEqualTo(4000);
		assertThat(JsonPath.<List<String>>read(before, "$.ranking[*].displayName")).containsExactly("앨리스", "밥",
				"캐럴");
		assertThat(myTotalFine(carol)).isEqualTo(2000);

		clock.set(D25.atTime(9, 0));
		approve(alice, request).andExpect(status().isOk()).andExpect(jsonPath("$.status").value("APPROVED"));

		Fine cancelled = fine(carolId, D24).orElseThrow();
		assertThat(cancelled.isCancelled()).isTrue();
		assertThat(cancelled.getCancelledAt()).isEqualTo(D25.atTime(9, 0));
		String board = board(bob);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].rawFine")).containsExactly(0, 2000, 1000);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(0, 2000, 1000);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(3000);
		assertThat(JsonPath.<List<String>>read(board, "$.ranking[*].displayName")).containsExactly("앨리스", "캐럴",
				"밥");
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].totalFine")).containsExactly(0, 1000, 2000);
		// 취소된 기록은 지우지 않고 취소 표시로 남는다(FR-019).
		assertThat(JsonPath.<List<Object>>read(board, "$.ledger")).hasSize(4);
		assertThat(JsonPath.<List<Boolean>>read(board,
				"$.ledger[?(@.displayName == '캐럴' && @.date == '2026-11-24')].cancelled"))
			.containsExactly(true);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.ledger[?(@.cancelled == true)].cancelled")).hasSize(1);
		assertThat(day(board, 2, 1)).containsEntry("status", "EXEMPT");
		assertThat(myTotalFine(carol)).isEqualTo(1000);
		assertThat(myTotalFine(bob)).isEqualTo(2000);
	}

	// 시나리오 6: 지난 날짜로 신청하면 신청되지 않고 지난 날짜는 신청할 수 없다는 안내가 나온다.
	@Test
	void 시나리오6_지난_날짜로_신청하면_400이고_지난_날짜는_신청할_수_없다는_안내가_나온다() throws Exception {
		clock.set(D25.atTime(9, 0));

		apply(bob, D24, "병원 진료").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("지난 날짜는 면제를 신청할 수 없어요."));

		assertThat(exemptionRepository.count()).isZero();
	}

	// 시나리오 7: 방장 자신의 신청은 승인 절차 없이 바로 면제다.
	@Test
	void 시나리오7_방장이_신청하면_승인_절차_없이_바로_승인된다() throws Exception {
		clock.set(D25.atTime(9, 0));

		apply(alice, D25, "출장").andExpect(status().isCreated())
			.andExpect(jsonPath("$.membershipId").value(aliceId))
			.andExpect(jsonPath("$.status").value("APPROVED"))
			.andExpect(jsonPath("$.createdAt").value("2026-11-25T09:00:00+09:00"))
			.andExpect(jsonPath("$.decidedAt").value("2026-11-25T09:00:00+09:00"));

		assertThat(day(board(bob), 0, 2)).containsEntry("status", "EXEMPT");
		settleJustAfterMidnight(D26);
		assertThat(fine(aliceId, D25)).isEmpty();
	}

	// ==== 신청 규칙 (FR-034) ====

	@Test
	void 같은_날에_대기나_승인된_신청이_있으면_409이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D26, "병원 진료");

		apply(bob, D26, "다시").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_REQUESTED"))
			.andExpect(jsonPath("$.message").value("이미 면제를 신청한 날이에요."));
		approve(alice, request).andExpect(status().isOk());
		apply(bob, D26, "또 다시").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_REQUESTED"));
		// 다른 사람이나 다른 날짜는 된다.
		applyOk(carol, D26, "병원 진료");
		applyOk(bob, D27, "병원 진료");
		assertThat(exemptionRepository.count()).isEqualTo(3);
	}

	@Test
	void 이미_인정된_인증이_있는_날은_신청할_수_없고_반려만_된_날은_신청할_수_있다() throws Exception {
		clock.set(D25.atTime(9, 0));
		upload(bob);
		long carolCert = upload(carol);
		clock.set(D25.atTime(9, 30));
		mockMvc.perform(post("/api/certifications/{id}/reject", carolCert).session(alice)).andExpect(status().isOk());

		apply(bob, D25, "병원 진료").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_CERTIFIED"))
			.andExpect(jsonPath("$.message").value("이미 인증한 날은 면제를 신청할 수 없어요."));
		apply(carol, D25, "병원 진료").andExpect(status().isCreated());
	}

	@Test
	void 거절된_날은_다시_신청할_수_있다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long first = applyOk(bob, D26, "병원 진료");
		clock.set(D25.atTime(10, 0));
		rejectRequest(alice, first).andExpect(status().isOk());

		clock.set(D25.atTime(11, 0));
		long second = applyOk(bob, D26, "진단서 첨부");

		String mine = list(bob);
		assertThat(JsonPath.<List<Integer>>read(mine, "$[*].id")).containsExactly((int) second, (int) first);
		assertThat(JsonPath.<List<String>>read(mine, "$[*].status")).containsExactly("PENDING", "REJECTED");
		approve(alice, second).andExpect(status().isOk());
		clock.set(D26.atTime(12, 0));
		assertThat(day(board(alice), 1, 3)).containsEntry("status", "EXEMPT");
	}

	@Test
	void 종료일보다_뒤의_날짜는_409이다() throws Exception {
		clock.set(D25.atTime(9, 0));

		apply(bob, GRACE, "병원 진료").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"))
			.andExpect(jsonPath("$.message").value("그룹 기간 안의 날짜만 면제를 신청할 수 있어요."));
		apply(bob, END, "병원 진료").andExpect(status().isCreated());
	}

	// data-model.md "할 수 있는 시기": 면제 신청은 시작일 ~ 종료일에만 할 수 있다.
	@Test
	void 그룹이_시작하기_전이나_종료일이_지난_뒤에는_신청할_수_없다() throws Exception {
		clock.set(D23.atTime(9, 0));
		String upcoming = createGroup(mockMvc, alice, "다음 주", "2026-11-30", "2026-12-06", 1000, null);
		join(mockMvc, bob, inviteCode(upcoming));
		mockMvc.perform(post("/api/groups/{groupId}/exemptions", id(upcoming)).session(bob)
			.contentType(MediaType.APPLICATION_JSON)
			.content(body("2026-11-30", "병원 진료")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"))
			.andExpect(jsonPath("$.message").value("그룹 기간이 아니라 면제를 신청할 수 없어요."));

		clock.set(GRACE.atTime(9, 0));
		apply(bob, GRACE, "병원 진료").andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"));
		assertThat(exemptionRepository.count()).isZero();
	}

	// 참여하기 전의 날짜는 언제나 오늘보다 앞이므로 "지난 날짜"로 거부된다.
	@Test
	void 기간_중에_참여한_사람이_참여_전_날짜를_신청하면_지난_날짜로_거부된다() throws Exception {
		clock.set(D25.atTime(9, 0));
		join(mockMvc, dave, inviteCode(mockMvc.perform(get("/api/groups/{groupId}", groupId).session(alice))
			.andReturn()
			.getResponse()
			.getContentAsString()));

		apply(dave, D24, "참여 전").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("지난 날짜는 면제를 신청할 수 없어요."));
		apply(dave, D25, "참여한 날").andExpect(status().isCreated());
	}

	@Test
	void 사유는_1자에서_100자이고_날짜와_사유가_없거나_형식이_틀리면_400이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		String hundred = "가".repeat(100);

		apply(bob, D25, "").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("사유를 입력해 주세요."));
		apply(bob, D25, "   ").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("사유를 입력해 주세요."));
		apply(bob, D25, hundred + "나").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("사유는 100자 이하로 입력해 주세요."));
		postRaw(bob, "{\"date\":\"2026-11-25\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("사유를 입력해 주세요."));
		postRaw(bob, "{\"reason\":\"병원 진료\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value("날짜를 입력해 주세요."));
		postRaw(bob, "{\"date\":\"11월 25일\",\"reason\":\"병원 진료\"}").andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
		assertThat(exemptionRepository.count()).isZero();

		apply(bob, D25, hundred).andExpect(status().isCreated()).andExpect(jsonPath("$.reason").value(hundred));
	}

	// ==== 목록과 권한 (FR-010) ====

	@Test
	void 구성원은_자기_신청만_보고_방장은_그룹의_모든_신청을_최근에_낸_순으로_본다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long bobRequest = applyOk(bob, D26, "병원 진료");
		clock.set(D25.atTime(9, 10));
		long carolRequest = applyOk(carol, D27, "출장");
		clock.set(D25.atTime(9, 20));
		long aliceRequest = applyOk(alice, END, "가족 행사");

		assertThat(JsonPath.<List<Integer>>read(list(alice), "$[*].id")).containsExactly((int) aliceRequest,
				(int) carolRequest, (int) bobRequest);
		assertThat(JsonPath.<List<String>>read(list(alice), "$[*].displayName")).containsExactly("앨리스", "캐럴", "밥");
		assertThat(JsonPath.<List<Integer>>read(list(bob), "$[*].id")).containsExactly((int) bobRequest);
		assertThat(JsonPath.<List<Integer>>read(list(carol), "$[*].id")).containsExactly((int) carolRequest);
		assertThat(JsonPath.<List<Object>>read(list(alice), "$[?(@.status == 'PENDING')]")).hasSize(2);
	}

	@Test
	void 구성원이_아니면_403이고_없는_그룹과_신청은_404이며_로그인하지_않으면_401이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D26, "병원 진료");

		mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(dave))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		apply(dave, D26, "남").andExpect(status().isForbidden());
		approve(dave, request).andExpect(status().isForbidden());
		rejectRequest(dave, request).andExpect(status().isForbidden());

		mockMvc.perform(get("/api/groups/{groupId}/exemptions", 999_999).session(alice))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
		approve(alice, 999_999).andExpect(status().isNotFound())
			.andExpect(jsonPath("$.message").value("면제 신청을 찾을 수 없어요."));
		rejectRequest(alice, 999_999).andExpect(status().isNotFound());

		MockHttpSession anonymous = new MockHttpSession();
		mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(anonymous))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		apply(anonymous, D26, "로그인 안 함").andExpect(status().isUnauthorized());
		approve(anonymous, request).andExpect(status().isUnauthorized());
		rejectRequest(anonymous, request).andExpect(status().isUnauthorized());

		assertThat(exemptionRepository.findById(request).orElseThrow().getStatus()).isEqualTo(ExemptionStatus.PENDING);
		assertThat(exemptionRepository.count()).isEqualTo(1);
	}

	@Test
	void 방장이_아닌_구성원이_승인하거나_거절하면_403이고_그대로_대기다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long carolRequest = applyOk(carol, D26, "병원 진료");
		long bobRequest = applyOk(bob, D26, "병원 진료");

		approve(bob, carolRequest).andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.message").value("방장만 면제를 승인하거나 거절할 수 있어요."));
		rejectRequest(bob, carolRequest).andExpect(status().isForbidden());
		approve(bob, bobRequest).andExpect(status().isForbidden());

		assertThat(exemptionRepository.findAll()).extracting(Exemption::getStatus)
			.containsOnly(ExemptionStatus.PENDING);
	}

	// ==== 처리 규칙 (FR-035) ====

	@Test
	void 이미_처리된_신청을_다시_승인하거나_거절하면_409이고_상태는_그대로다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long approved = applyOk(bob, D26, "병원 진료");
		long rejected = applyOk(carol, D26, "출장");
		long ownerOwn = applyOk(alice, D26, "가족 행사");
		clock.set(D25.atTime(10, 0));
		approve(alice, approved).andExpect(status().isOk());
		rejectRequest(alice, rejected).andExpect(status().isOk());

		clock.set(D25.atTime(11, 0));
		approve(alice, approved).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_DECIDED"))
			.andExpect(jsonPath("$.message").value("이미 처리된 면제 신청이에요."));
		rejectRequest(alice, approved).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_DECIDED"));
		approve(alice, rejected).andExpect(status().isConflict());
		rejectRequest(alice, rejected).andExpect(status().isConflict());
		rejectRequest(alice, ownerOwn).andExpect(status().isConflict());

		Exemption a = exemptionRepository.findById(approved).orElseThrow();
		assertThat(a.getStatus()).isEqualTo(ExemptionStatus.APPROVED);
		assertThat(a.getDecidedAt()).isEqualTo(D25.atTime(10, 0));
		assertThat(exemptionRepository.findById(rejected).orElseThrow().getStatus())
			.isEqualTo(ExemptionStatus.REJECTED);
	}

	// Edge Case, FR-035: 처리는 종료 다음 날 끝까지. 그 뒤에도 대기 중인 신청은 거절로 보이고 더는 처리할 수 없다.
	@Test
	void 종료_다음_날까지는_처리할_수_있고_그_뒤에는_대기_신청이_거절로_보이며_처리할_수_없다() throws Exception {
		clock.set(END.atTime(9, 0));
		long bobRequest = applyOk(bob, END, "병원 진료");
		long carolRequest = applyOk(carol, END, "출장");

		// 종료 다음 날(GRACE): 종료일 벌금이 붙은 뒤에도 승인하면 취소된다.
		settleJustAfterMidnight(GRACE);
		assertThat(fine(bobId, END)).isPresent();
		assertThat(fine(carolId, END)).isPresent();
		clock.set(GRACE.atTime(23, 59));
		assertThat(JsonPath.<List<String>>read(list(alice), "$[*].status")).containsOnly("PENDING");
		approve(alice, carolRequest).andExpect(status().isOk());
		assertThat(fine(carolId, END).orElseThrow().isCancelled()).isTrue();

		// 그 다음 날: 밥의 대기 신청은 거절로 보이고, 처리할 수 없고, 벌금은 그대로다.
		clock.set(AFTER_GRACE.atTime(0, 0, 1));
		String ownerList = list(alice);
		assertThat(JsonPath.<List<String>>read(ownerList, "$[?(@.id == %d)].status".formatted(bobRequest)))
			.containsExactly("REJECTED");
		assertThat(JsonPath.<List<Object>>read(ownerList, "$[?(@.id == %d)].decidedAt".formatted(bobRequest)))
			.containsExactly((Object) null);
		assertThat(JsonPath.<String>read(list(bob), "$[0].status")).isEqualTo("REJECTED");
		approve(alice, bobRequest).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"))
			.andExpect(jsonPath("$.message").value("면제를 처리할 수 있는 기간이 지났어요."));
		rejectRequest(alice, bobRequest).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"));
		assertThat(fine(bobId, END).orElseThrow().isCancelled()).isFalse();
		assertThat(day(board(alice), 1, 6)).containsEntry("status", "MISSED");
		assertThat(day(board(alice), 2, 6)).containsEntry("status", "EXEMPT");
	}

	// ==== 면제와 인증·반려 (Edge Case, US6 시나리오 8, FR-029) ====

	// 면제된 날에 올린 사진은 인증으로 기록되고 면제보다 먼저 보인다. 그 인증이 반려되면 벌금 없이 다시 면제로 보인다.
	@Test
	void 면제된_오늘에_올린_인증은_인증으로_보이고_반려되면_벌금_없이_다시_면제로_보인다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D25, "병원 진료");
		approve(alice, request).andExpect(status().isOk());

		clock.set(D25.atTime(12, 0));
		long cert = upload(bob);
		today(bob).andExpect(jsonPath("$.my.status").value("CERTIFIED")).andExpect(jsonPath("$.canUpload").value(false));
		assertThat(day(board(alice), 1, 2)).containsEntry("status", "CERTIFIED");

		clock.set(D25.atTime(13, 0));
		mockMvc.perform(post("/api/certifications/{id}/reject", cert).session(alice)).andExpect(status().isOk());

		today(bob).andExpect(jsonPath("$.my.status").value("EXEMPT")).andExpect(jsonPath("$.canUpload").value(true));
		assertThat(day(board(alice), 1, 2)).containsEntry("status", "EXEMPT");
		settleJustAfterMidnight(D26);
		assertThat(fine(bobId, D25)).isEmpty();
		// 11-23, 11-24의 미인증 2,000원만 붙는다.
		assertThat(myTotalFine(bob)).isEqualTo(2000);
	}

	// 정산이 끝난 지난 날의 인증을 반려해도, 그날 면제가 승인돼 있으면 벌금이 생기지 않는다.
	@Test
	void 면제된_지난_날의_인증을_반려해도_벌금이_생기지_않는다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D25, "병원 진료");
		approve(alice, request).andExpect(status().isOk());
		clock.set(D25.atTime(12, 0));
		long cert = upload(bob);
		settleJustAfterMidnight(D26);

		clock.set(D26.atTime(9, 0));
		mockMvc.perform(post("/api/certifications/{id}/reject", cert).session(alice)).andExpect(status().isOk());

		assertThat(fine(bobId, D25)).isEmpty();
		assertThat(day(board(alice), 1, 2)).containsEntry("status", "EXEMPT");
	}

	// data-model.md "날짜 한 칸의 상태" 2번: 앞으로의 날이라도 승인된 면제가 있으면 면제로 보인다.
	@Test
	void 앞날의_승인된_면제는_면제로_보이고_대기나_거절이면_아직_오지_않은_날이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long approved = applyOk(bob, D27, "출장");
		long rejected = applyOk(carol, D27, "출장");
		applyOk(carol, END, "출장");
		approve(alice, approved).andExpect(status().isOk());
		rejectRequest(alice, rejected).andExpect(status().isOk());

		String board = board(carol);
		assertThat(day(board, 1, 4)).containsEntry("status", "EXEMPT");
		assertThat(day(board, 2, 4)).containsEntry("status", "FUTURE");
		assertThat(day(board, 2, 6)).containsEntry("status", "FUTURE");
		// 면제된 날은 인증한 날 수에 세지 않는다(FR-017).
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].certifiedDays")).containsOnly(0);
	}

	// ==== 상한과 겹칠 때 (US7 시나리오 6, FR-032) ====

	// 하루 1,000원, 상한 2,000원에서 사흘을 빠져 누적 2,000원인 사람의 하루 벌금이 면제 승인으로 취소되면
	// 남은 벌금 대상 날이 이틀이므로 누적 벌금은 2,000원 그대로다.
	@Test
	void 상한에_닿은_사람의_벌금_하루가_면제로_취소돼도_남은_이틀로_누적_벌금은_상한_그대로다() throws Exception {
		cleanUpGroupOnly();
		setUpGroup(2000);
		everyoneButBobUploads(D23);
		everyoneButBobUploads(D24);
		clock.set(D25.atTime(9, 0));
		long request = applyOk(bob, D25, "병원 진료");
		everyoneButBobUploads(D25);
		settleJustAfterMidnight(D26);
		assertThat(bobFine(board(alice))).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);

		clock.set(D26.atTime(9, 0));
		approve(alice, request).andExpect(status().isOk());

		String board = board(alice);
		assertThat(bobFine(board)).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(2000);
		assertThat(JsonPath.<List<Boolean>>read(board, "$.ledger[*].cancelled")).containsExactly(true, false, false);
		assertThat(myTotalFine(bob)).isEqualTo(2000);
	}

	@Test
	void 상한에_닿았던_사람이_면제로_상한_아래로_내려오면_상한_도달이_풀린다() throws Exception {
		cleanUpGroupOnly();
		setUpGroup(2000);
		everyoneButBobUploads(D23);
		clock.set(D24.atTime(9, 0));
		long request = applyOk(bob, D24, "병원 진료");
		everyoneButBobUploads(D24);
		settleJustAfterMidnight(D25);
		assertThat(bobFine(board(alice))).containsEntry("rawFine", 2000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);

		clock.set(D25.atTime(9, 0));
		approve(alice, request).andExpect(status().isOk());

		String board = board(alice);
		assertThat(bobFine(board)).containsEntry("rawFine", 1000)
			.containsEntry("totalFine", 1000)
			.containsEntry("capReached", false);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(1000);
		assertThat(myTotalFine(bob)).isEqualTo(1000);
	}

	// ==== 도우미 ====

	/** 기본 그룹을 지우고(사용자는 남긴다) 다른 설정으로 다시 만들 때 쓴다. */
	private void cleanUpGroupOnly() {
		exemptionRepository.deleteAllInBatch();
		fineRepository.deleteAllInBatch();
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
	}

	private ResultActions apply(MockHttpSession session, LocalDate date, String reason) throws Exception {
		return postRaw(session, body(date.toString(), reason));
	}

	private long applyOk(MockHttpSession session, LocalDate date, String reason) throws Exception {
		return id(apply(session, date, reason).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString());
	}

	private ResultActions postRaw(MockHttpSession session, String json) throws Exception {
		return mockMvc.perform(post("/api/groups/{groupId}/exemptions", groupId).session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private static String body(String date, String reason) {
		return "{\"date\":\"%s\",\"reason\":\"%s\"}".formatted(date, reason);
	}

	private ResultActions approve(MockHttpSession session, long exemptionId) throws Exception {
		return mockMvc.perform(post("/api/exemptions/{id}/approve", exemptionId).session(session));
	}

	private ResultActions rejectRequest(MockHttpSession session, long exemptionId) throws Exception {
		return mockMvc.perform(post("/api/exemptions/{id}/reject", exemptionId).session(session));
	}

	private String list(MockHttpSession session) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/exemptions", groupId).session(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private long upload(MockHttpSession session) throws Exception {
		return id(uploadJpeg(mockMvc, session, groupId).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString());
	}

	/** 그날 정오에 앨리스와 캐럴이 올린다(밥은 빠진다). */
	private void everyoneButBobUploads(LocalDate date) throws Exception {
		clock.set(date.atTime(12, 0));
		upload(alice);
		upload(carol);
	}

	/** 그날 자정 직후(00:00:05)로 시계를 맞추고 어제까지 정산한다. */
	private void settleJustAfterMidnight(LocalDate day) {
		clock.set(day.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
	}

	private Optional<Fine> fine(long membershipId, LocalDate date) {
		return fineRepository.findByMembershipIdAndFineDate(membershipId, date);
	}

	private ResultActions today(MockHttpSession session) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(session))
			.andExpect(status().isOk());
	}

	private String todayJson(MockHttpSession session) throws Exception {
		return today(session).andReturn().getResponse().getContentAsString();
	}

	private int myTotalFine(MockHttpSession session) throws Exception {
		return JsonPath.read(todayJson(session), "$.myTotalFine");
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

	private static Map<String, Object> day(String board, int row, int day) {
		return JsonPath.read(board, "$.rows[%d].days[%d]".formatted(row, day));
	}

	private static long membershipId(String groupJson, int index) {
		return ((Number) JsonPath.read(groupJson, "$.members[%d].membershipId".formatted(index))).longValue();
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-exemption-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
