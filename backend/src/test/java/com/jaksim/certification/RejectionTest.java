package com.jaksim.certification;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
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
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.fine.Fine;
import com.jaksim.fine.FineReason;
import com.jaksim.fine.FineRepository;
import com.jaksim.fine.SettlementService;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 방장 반려(spec.md US6 시나리오 1~7, 9와 Edge Case, FR-010, FR-028~FR-031, contracts/api.md "폰 화면", "PC 현황판").
 * 시나리오 8(면제가 승인된 날의 반려)은 면제 기능(US8)에서 확인한다.
 *
 * <pre>
 * 그룹 기간 2026-11-23 ~ 2026-11-29(종료 다음 날 11-30까지 반려 가능), 하루 벌금 1,000원, 상한 2,000원.
 * 앨리스가 방장, 밥과 캐럴은 구성원(모두 11-23 참여), 데이브는 남이다.
 * 현황판 줄 순서: 0 앨리스, 1 밥, 2 캐럴. 칸 번호: 0 = 11-23, 1 = 11-24, 2 = 11-25, ..., 6 = 11-29.
 * </pre>
 *
 * 시계는 테스트마다 고정한다. 정산은 SettlementService를 직접 부른다(자동 정산은 테스트에서 꺼져 있다).
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class RejectionTest {

	static final LocalDate D23 = LocalDate.of(2026, 11, 23);
	static final LocalDate D24 = LocalDate.of(2026, 11, 24);
	static final LocalDate D25 = LocalDate.of(2026, 11, 25);
	static final LocalDate D26 = LocalDate.of(2026, 11, 26);
	static final LocalDate END = LocalDate.of(2026, 11, 29);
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
		clock.set(D23.atTime(8, 0));
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		carol = signup(mockMvc, "carol01", "캐럴");
		dave = signup(mockMvc, "dave01", "데이브");
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-23", "2026-11-29", 1000, 2000);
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

	// ==== spec.md US6 수용 시나리오 ====

	// 시나리오 1: 오늘 올린 인증을 방장이 반려하면 "인정 안 함"이 되고, 그 구성원의 오늘은 "반려됨"이며 다시 올릴 수 있다.
	@Test
	void 시나리오1_오늘_인증을_반려하면_REJECTED가_되고_오늘_상태는_반려됨이며_다시_올릴_수_있다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);
		clock.set(D25.atTime(10, 30));

		reject(alice, cert).andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(cert))
			.andExpect(jsonPath("$.membershipId").value(bobId))
			.andExpect(jsonPath("$.date").value("2026-11-25"))
			.andExpect(jsonPath("$.status").value("REJECTED"))
			.andExpect(jsonPath("$.uploadedAt").value("2026-11-25T09:00:00+09:00"))
			.andExpect(jsonPath("$.photoUrl").value("/api/certifications/" + cert + "/photo"))
			.andExpect(jsonPath("$.canReject").value(false));

		Certification saved = certificationRepository.findById(cert).orElseThrow();
		assertThat(saved.getStatus()).isEqualTo(CertificationStatus.REJECTED);
		assertThat(saved.getRejectedAt()).isEqualTo(D25.atTime(10, 30));
		today(bob).andExpect(jsonPath("$.my.status").value("REJECTED"))
			.andExpect(jsonPath("$.my.certification").isEmpty())
			.andExpect(jsonPath("$.canUpload").value(true));
		// 오늘은 아직 정산되지 않았으므로 벌금이 없다.
		assertThat(fineRepository.count()).isZero();
	}

	// 시나리오 2: 반려된 뒤 자정 전에 다시 올리면 인정되고, 자정이 지나도 벌금이 붙지 않는다.
	@Test
	void 시나리오2_오늘_반려된_뒤_다시_올리면_인정되고_today가_CERTIFIED이며_자정이_지나도_벌금이_없다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long first = upload(bob);
		clock.set(D25.atTime(9, 30));
		reject(alice, first).andExpect(status().isOk());

		clock.set(D25.atTime(23, 50));
		long second = upload(bob);

		today(bob).andExpect(jsonPath("$.my.status").value("CERTIFIED"))
			.andExpect(jsonPath("$.my.certification.id").value(second))
			.andExpect(jsonPath("$.my.certification.status").value("APPROVED"))
			.andExpect(jsonPath("$.canUpload").value(false));
		assertThat(day(board(alice), 1, 2)).containsEntry("status", "CERTIFIED")
			.containsEntry("certificationId", (int) second);

		clock.set(D26.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();

		assertThat(fine(bobId, D25)).isEmpty();
	}

	// 시나리오 3: 오늘 반려된 뒤 다시 올리지 않고 자정이 지나면 그날 벌금이 사유 "반려"로 붙는다.
	@Test
	void 시나리오3_반려된_뒤_다시_올리지_않고_자정이_지나면_사유_REJECTED_벌금이_붙는다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);
		clock.set(D25.atTime(10, 0));
		reject(alice, cert).andExpect(status().isOk());

		clock.set(D26.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();

		Fine fine = fine(bobId, D25).orElseThrow();
		assertThat(fine.getReason()).isEqualTo(FineReason.REJECTED);
		assertThat(fine.getAmount()).isEqualTo(1000);
		assertThat(fine.isCancelled()).isFalse();
	}

	// 시나리오 4: 지난 날짜(이미 정산된 날)의 인증을 반려하면 그 자리에서 사유 "반려" 벌금이 붙고,
	// 현황판의 누적 벌금·공동 기금·정산 내역에 바로 보인다.
	@Test
	void 시나리오4_지난_날짜를_반려하면_바로_사유_REJECTED_벌금이_붙고_현황판에_보인다() throws Exception {
		everyoneUploads(D23);
		everyoneUploads(D24);
		long bob1124 = certId(bobId, D24);
		clock.set(D25.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
		assertThat(fineRepository.count()).isZero();

		clock.set(D25.atTime(12, 0));
		reject(alice, bob1124).andExpect(status().isOk());

		Fine fine = fine(bobId, D24).orElseThrow();
		assertThat(fine.getReason()).isEqualTo(FineReason.REJECTED);
		assertThat(fine.getAmount()).isEqualTo(1000);

		String board = board(carol);
		assertThat(day(board, 1, 1)).containsEntry("status", "REJECTED");
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].totalFine")).containsExactly(0, 1000, 0);
		assertThat(JsonPath.<List<Integer>>read(board, "$.fines[*].rawFine")).containsExactly(0, 1000, 0);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(1000);
		List<Map<String, Object>> ledger = JsonPath.read(board, "$.ledger");
		assertThat(ledger).hasSize(1);
		assertThat(ledger.getFirst()).containsEntry("date", "2026-11-24")
			.containsEntry("membershipId", (int) bobId)
			.containsEntry("displayName", "밥")
			.containsEntry("amount", 1000)
			.containsEntry("reason", "REJECTED")
			.containsEntry("cancelled", false);
		// 반려된 날은 인증한 날로 세지 않아 밥이 꼴찌가 된다.
		assertThat(JsonPath.<List<String>>read(board, "$.ranking[*].displayName")).containsExactly("앨리스", "캐럴", "밥");
		assertThat(JsonPath.<List<Integer>>read(board, "$.ranking[*].certifiedDays")).containsExactly(2, 2, 1);
		today(bob).andExpect(jsonPath("$.myTotalFine").value(1000));
	}

	// 시나리오 5: 방장이 아닌 구성원은 반려 기능이 보이지 않고(canReject false), 시도해도 거부된다(403).
	@Test
	void 시나리오5_방장이_아닌_구성원은_canReject가_false이고_반려를_시도하면_403이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long bobCert = upload(bob);
		long carolCert = upload(carol);

		reject(carol, bobCert).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
		reject(bob, carolCert).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));

		assertThat(certificationRepository.findById(bobCert).orElseThrow().getStatus())
			.isEqualTo(CertificationStatus.APPROVED);
		assertThat(certificationRepository.findById(bobCert).orElseThrow().getRejectedAt()).isNull();
		// 구성원에게는 폰 화면과 현황판 어디에도 반려 버튼이 없다.
		today(carol).andExpect(jsonPath("$.members[1].certification.canReject").value(false))
			.andExpect(jsonPath("$.members[2].certification.canReject").value(false));
		mockMvc.perform(get("/api/groups/{groupId}/board", groupId).session(carol))
			.andExpect(jsonPath("$.rows[*].days[*].canReject", everyItem(is(false))));
		// 방장에게는 남의 인증에 반려 버튼이 있다.
		today(alice).andExpect(jsonPath("$.members[1].certification.canReject").value(true))
			.andExpect(jsonPath("$.members[2].certification.canReject").value(true));
		String ownerBoard = board(alice);
		assertThat(day(ownerBoard, 1, 2)).containsEntry("canReject", true);
		assertThat(day(ownerBoard, 2, 2)).containsEntry("canReject", true);
	}

	// 시나리오 6: 방장 자신이 올린 인증은 반려할 수 없다(409, canReject false).
	@Test
	void 시나리오6_방장_자신의_인증은_canReject가_false이고_반려하면_409다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long aliceCert = upload(alice);

		reject(alice, aliceCert).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("CANNOT_REJECT_OWN"))
			.andExpect(jsonPath("$.message").value("내 인증은 반려할 수 없어요."));

		assertThat(certificationRepository.findById(aliceCert).orElseThrow().getStatus())
			.isEqualTo(CertificationStatus.APPROVED);
		today(alice).andExpect(jsonPath("$.my.certification.canReject").value(false));
		assertThat(day(board(alice), 0, 2)).containsEntry("status", "CERTIFIED").containsEntry("canReject", false);
	}

	// 시나리오 7: 반려된 구성원은 폰 화면에서 어느 날의 인증이 반려됐는지 본다.
	// myRejections는 본인 것만, 반려된 시각이 최신인 순이다.
	@Test
	void 시나리오7_myRejections에는_내_반려만_반려된_시각이_최신인_순으로_온다() throws Exception {
		clock.set(D23.atTime(12, 0));
		long bob1123 = upload(bob);
		long carol1123 = upload(carol);
		clock.set(D24.atTime(12, 0));
		long bob1124 = upload(bob);

		// 날짜 순서와 반려한 순서를 엇갈리게 한다: 11-24 것을 먼저, 11-23 것을 나중에 반려한다.
		clock.set(D25.atTime(9, 0));
		reject(alice, bob1124).andExpect(status().isOk());
		clock.set(D25.atTime(9, 30));
		reject(alice, carol1123).andExpect(status().isOk());
		clock.set(D25.atTime(10, 0));
		reject(alice, bob1123).andExpect(status().isOk());

		String bobToday = todayJson(bob);
		List<Map<String, Object>> rejections = JsonPath.read(bobToday, "$.myRejections");
		assertThat(rejections).hasSize(2);
		assertThat(rejections.get(0)).containsOnlyKeys("certificationId", "date", "rejectedAt")
			.containsEntry("certificationId", (int) bob1123)
			.containsEntry("date", "2026-11-23")
			.containsEntry("rejectedAt", "2026-11-25T10:00:00+09:00");
		assertThat(rejections.get(1)).containsEntry("certificationId", (int) bob1124)
			.containsEntry("date", "2026-11-24")
			.containsEntry("rejectedAt", "2026-11-25T09:00:00+09:00");
		today(carol).andExpect(jsonPath("$.myRejections", hasSize(1)))
			.andExpect(jsonPath("$.myRejections[0].certificationId").value(carol1123));
		today(alice).andExpect(jsonPath("$.myRejections", hasSize(0)));
	}

	// 시나리오 9: 재인증한 사진이 다시 반려돼도 자정 전에 또 올리면 인정된다(횟수 제한 없음).
	@Test
	void 시나리오9_재인증이_다시_반려돼도_또_올리면_인정된다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long first = upload(bob);
		clock.set(D25.atTime(9, 30));
		reject(alice, first).andExpect(status().isOk());
		clock.set(D25.atTime(10, 0));
		long second = upload(bob);
		clock.set(D25.atTime(10, 30));
		reject(alice, second).andExpect(status().isOk());

		today(bob).andExpect(jsonPath("$.my.status").value("REJECTED")).andExpect(jsonPath("$.canUpload").value(true));
		clock.set(D25.atTime(11, 0));
		long third = upload(bob);

		today(bob).andExpect(jsonPath("$.my.status").value("CERTIFIED"))
			.andExpect(jsonPath("$.my.certification.id").value(third))
			.andExpect(jsonPath("$.myRejections", hasSize(2)));
	}

	// ==== Edge Case ====

	// 자정이 지난 직후 정산 전에 전날 인증이 반려돼도, 그날의 벌금은 한 번만 사유 "반려"로 기록된다.
	@Test
	void 정산_전에_전날_인증을_반려해도_정산_뒤_벌금은_사유_REJECTED로_한_번만_붙는다() throws Exception {
		everyoneUploads(D23);
		everyoneUploads(D24);
		clock.set(D25.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
		everyoneUploads(D25);
		long bob1125 = certId(bobId, D25);

		// 11-26 00:00:01, 자정 정산이 돌기 전.
		clock.set(D26.atTime(0, 0, 1));
		reject(alice, bob1125).andExpect(status().isOk());
		assertThat(fine(bobId, D25)).isEmpty();

		clock.set(D26.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
		assertThat(settlementService.settleThrough(D25).finesCreated()).isZero();

		assertThat(fineRepository.findAll()).singleElement().satisfies(f -> {
			assertThat(f.getFineDate()).isEqualTo(D25);
			assertThat(f.getReason()).isEqualTo(FineReason.REJECTED);
			assertThat(f.getAmount()).isEqualTo(1000);
		});
		assertThat(JsonPath.<List<Object>>read(board(carol), "$.ledger")).hasSize(1);
	}

	// 반려는 종료 다음 날 끝(23:59)까지만 할 수 있다(FR-031). 그 뒤에는 409이고 canReject도 false다.
	@Test
	void 반려는_종료_다음_날_끝까지만_되고_그_뒤에는_409이며_canReject도_false다() throws Exception {
		clock.set(END.atTime(12, 0));
		long bobCert = upload(bob);
		long carolCert = upload(carol);

		clock.set(END.plusDays(1).atTime(23, 59, 59));
		String graceBoard = board(alice);
		assertThat(JsonPath.<String>read(graceBoard, "$.group.phase")).isEqualTo("GRACE");
		assertThat(day(graceBoard, 1, 6)).containsEntry("canReject", true);
		reject(alice, bobCert).andExpect(status().isOk());

		clock.set(END.plusDays(2).atTime(0, 0));
		String closedBoard = board(alice);
		assertThat(day(closedBoard, 2, 6)).containsEntry("status", "CERTIFIED").containsEntry("canReject", false);
		reject(alice, carolCert).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"))
			.andExpect(jsonPath("$.message").value("반려할 수 있는 기간이 지났어요."));
		assertThat(certificationRepository.findById(carolCert).orElseThrow().getStatus())
			.isEqualTo(CertificationStatus.APPROVED);
	}

	// 지난 날짜의 인증이 반려됐는데 이미 상한에 닿아 있으면, 벌금 기록은 남지만 누적 벌금은 늘지 않는다.
	@Test
	void 상한에_닿은_사람의_지난_인증을_반려하면_기록은_남고_누적_벌금은_그대로다() throws Exception {
		clock.set(D23.atTime(12, 0));
		upload(alice);
		upload(carol);
		clock.set(D24.atTime(12, 0));
		upload(alice);
		upload(carol);
		everyoneUploads(D25);
		long bob1125 = certId(bobId, D25);
		clock.set(D26.atTime(0, 0, 5));
		settlementService.settleThroughYesterday();
		// 밥은 11-23, 11-24를 빠져 2,000원(상한)에 닿았다.
		assertThat(JsonPath.<Integer>read(board(carol), "$.fines[1].totalFine")).isEqualTo(2000);

		clock.set(D26.atTime(9, 0));
		reject(alice, bob1125).andExpect(status().isOk());

		assertThat(fine(bobId, D25).orElseThrow().getReason()).isEqualTo(FineReason.REJECTED);
		String board = board(carol);
		assertThat(JsonPath.<Map<String, Object>>read(board, "$.fines[1]")).containsEntry("rawFine", 3000)
			.containsEntry("totalFine", 2000)
			.containsEntry("capReached", true);
		assertThat(JsonPath.<Integer>read(board, "$.fund")).isEqualTo(2000);
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[*].reason")).containsExactly("REJECTED", "MISSED",
				"MISSED");
		assertThat(JsonPath.<List<String>>read(board, "$.ledger[*].date")).containsExactly("2026-11-25", "2026-11-24",
				"2026-11-23");
	}

	// ==== 그 밖의 규칙 ====

	@Test
	void 이미_반려된_인증을_다시_반려하면_409이고_반려한_시각은_그대로다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);
		clock.set(D25.atTime(10, 0));
		reject(alice, cert).andExpect(status().isOk());

		clock.set(D25.atTime(11, 0));
		reject(alice, cert).andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_REJECTED"))
			.andExpect(jsonPath("$.message").value("이미 반려된 인증이에요."));

		assertThat(certificationRepository.findById(cert).orElseThrow().getRejectedAt())
			.isEqualTo(D25.atTime(10, 0));
	}

	@Test
	void 없는_인증은_404_구성원이_아니면_403_로그인하지_않으면_401이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);

		reject(alice, cert + 1000).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
		reject(dave, cert).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
		mockMvc.perform(post("/api/certifications/{id}/reject", cert)).andExpect(status().isUnauthorized());
		assertThat(certificationRepository.findById(cert).orElseThrow().getStatus())
			.isEqualTo(CertificationStatus.APPROVED);
	}

	// FR-010: 반려된 사진은 올린 본인과 방장만 볼 수 있다.
	@Test
	void 반려된_사진은_올린_본인과_방장만_200이고_다른_구성원은_403이다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);
		photo(carol, cert).andExpect(status().isOk());
		reject(alice, cert).andExpect(status().isOk());

		photo(bob, cert).andExpect(status().isOk());
		photo(alice, cert).andExpect(status().isOk());
		photo(carol, cert).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
		photo(dave, cert).andExpect(status().isForbidden());
	}

	// contracts/api.md: 현황판의 REJECTED 칸은 방장에게만 certificationId를 담는다(올린 본인에게도 null).
	@Test
	void 현황판의_REJECTED_칸은_방장에게만_certificationId가_있고_canReject는_모두_false다() throws Exception {
		clock.set(D25.atTime(9, 0));
		long cert = upload(bob);
		clock.set(D25.atTime(10, 0));
		reject(alice, cert).andExpect(status().isOk());

		assertThat(day(board(alice), 1, 2)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", (int) cert)
			.containsEntry("canReject", false);
		assertThat(day(board(bob), 1, 2)).containsEntry("status", "REJECTED").containsEntry("certificationId", null);
		assertThat(day(board(carol), 1, 2)).containsEntry("status", "REJECTED")
			.containsEntry("certificationId", null);
	}

	@Test
	void 현황판_canReject는_방장이_보는_남의_인증된_칸에만_true다() throws Exception {
		everyoneUploads(D23);
		clock.set(D24.atTime(12, 0));

		String ownerBoard = board(alice);
		// 지난날 인증(11-23): 방장 자신의 줄은 false, 밥과 캐럴은 true. 인증이 없는 칸(11-24 미인증, 앞날)은 false.
		assertThat(day(ownerBoard, 0, 0)).containsEntry("canReject", false);
		assertThat(day(ownerBoard, 1, 0)).containsEntry("canReject", true);
		assertThat(day(ownerBoard, 2, 0)).containsEntry("canReject", true);
		assertThat(day(ownerBoard, 1, 1)).containsEntry("status", "MISSED").containsEntry("canReject", false);
		assertThat(day(ownerBoard, 1, 2)).containsEntry("status", "FUTURE").containsEntry("canReject", false);
		assertThat(JsonPath.<List<Boolean>>read(board(bob), "$.rows[*].days[*].canReject")).containsOnly(false);
	}

	// ==== 도우미 ====

	private ResultActions reject(MockHttpSession session, long certId) throws Exception {
		return mockMvc.perform(post("/api/certifications/{certId}/reject", certId).session(session));
	}

	private ResultActions photo(MockHttpSession session, long certId) throws Exception {
		return mockMvc.perform(get("/api/certifications/{certId}/photo", certId).session(session));
	}

	private long upload(MockHttpSession session) throws Exception {
		return id(uploadJpeg(mockMvc, session, groupId).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString());
	}

	/** 그날 정오에 세 사람이 모두 올린다. */
	private void everyoneUploads(LocalDate date) throws Exception {
		clock.set(date.atTime(12, 0));
		upload(alice);
		upload(bob);
		upload(carol);
	}

	private long certId(long membershipId, LocalDate date) {
		return certificationRepository.findByGroupIdAndCertDate(groupId, date)
			.stream()
			.filter(c -> c.getMembership().getId() == membershipId)
			.findFirst()
			.orElseThrow()
			.getId();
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

	private String board(MockHttpSession session) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/board", groupId).session(session))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	private static Map<String, Object> day(String board, int row, int day) {
		return JsonPath.read(board, "$.rows[%d].days[%d]".formatted(row, day));
	}

	private static long membershipId(String groupJson, int index) {
		return ((Number) JsonPath.read(groupJson, "$.members[%d].membershipId".formatted(index))).longValue();
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-rejection-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

}
