package com.jaksim.board;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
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
import com.jaksim.certification.CertificationRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 폰 화면의 today (contracts/api.md "폰 화면", FR-011, FR-014, US2 시나리오 1·3·4·6).
 * 고정 시계 기준 오늘 = 2026-11-26. 그룹 기간 = 2026-11-26 ~ 2026-12-09.
 * 앨리스(방장), 밥, 캐럴이 참여한 순서로 구성원이고 데이브는 남이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class TodayApiTest {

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

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession carol;
	MockHttpSession dave;
	long groupId;
	long aliceMembershipId;
	long bobMembershipId;
	long carolMembershipId;

	@BeforeEach
	void setUp() throws Exception {
		clock.setToday(TODAY);
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		carol = signup(mockMvc, "carol01", "캐럴");
		dave = signup(mockMvc, "dave01", "데이브");
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-26", "2026-12-09", 1000, null);
		groupId = id(group);
		join(mockMvc, bob, inviteCode(group));
		String joined = join(mockMvc, carol, inviteCode(group));
		aliceMembershipId = membershipId(joined, 0);
		bobMembershipId = membershipId(joined, 1);
		carolMembershipId = membershipId(joined, 2);
	}

	@AfterEach
	void cleanUp() throws IOException {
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

	private static long membershipId(String groupDetail, int index) {
		return ((Number) JsonPath.read(groupDetail, "$.members[%d].membershipId".formatted(index))).longValue();
	}

	private ResultActions today(MockHttpSession session, long groupId) throws Exception {
		return mockMvc.perform(get("/api/groups/{groupId}/today", groupId).session(session));
	}

	// US2 시나리오 1: 목표와 "오늘 미인증", 올리기 가능.
	@Test
	void 아무도_인증하지_않은_날에는_모두_MISSED이고_올릴_수_있다() throws Exception {
		today(alice, groupId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value("2026-11-26"))
			.andExpect(jsonPath("$.goal").value("매일 운동"))
			.andExpect(jsonPath("$.phase").value("ACTIVE"))
			.andExpect(jsonPath("$.canUpload").value(true))
			.andExpect(jsonPath("$.my.membershipId").value(aliceMembershipId))
			.andExpect(jsonPath("$.my.displayName").value("앨리스"))
			.andExpect(jsonPath("$.my.status").value("MISSED"))
			.andExpect(content().string(containsString("\"certification\":null")))
			.andExpect(jsonPath("$.members", hasSize(3)))
			.andExpect(jsonPath("$.members[0].membershipId").value(aliceMembershipId))
			.andExpect(jsonPath("$.members[1].membershipId").value(bobMembershipId))
			.andExpect(jsonPath("$.members[1].displayName").value("밥"))
			.andExpect(jsonPath("$.members[2].membershipId").value(carolMembershipId))
			.andExpect(jsonPath("$.members[*].status").value(org.hamcrest.Matchers.everyItem(
					org.hamcrest.Matchers.is("MISSED"))))
			.andExpect(jsonPath("$.myRejections", hasSize(0)));
	}

	// 벌금 테이블은 US4에서 만든다. 정산이 없으면 0이다.
	@Test
	void 정산이_없으면_내_누적_벌금은_0이다() throws Exception {
		today(bob, groupId).andExpect(status().isOk()).andExpect(jsonPath("$.myTotalFine").value(0));
	}

	// US2 시나리오 3: 이미 인증했으면 완료 상태와 내 사진, 또 올릴 수 없다.
	@Test
	void 내가_오늘_인증했으면_CERTIFIED와_내_인증이_나오고_올릴_수_없다() throws Exception {
		long certId = id(uploadJpeg(mockMvc, bob, groupId).andReturn().getResponse().getContentAsString());

		today(bob, groupId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.canUpload").value(false))
			.andExpect(jsonPath("$.my.status").value("CERTIFIED"))
			.andExpect(jsonPath("$.my.certification.id").value(certId))
			.andExpect(jsonPath("$.my.certification.membershipId").value(bobMembershipId))
			.andExpect(jsonPath("$.my.certification.date").value("2026-11-26"))
			.andExpect(jsonPath("$.my.certification.status").value("APPROVED"))
			.andExpect(jsonPath("$.my.certification.uploadedAt").value("2026-11-26T12:00:00+09:00"))
			.andExpect(jsonPath("$.my.certification.photoUrl").value("/api/certifications/" + certId + "/photo"))
			.andExpect(jsonPath("$.my.certification.canReject").value(false));
	}

	// US2 시나리오 4: 인증한 친구의 사진과 이름, 인증하지 않은 친구는 미인증.
	@Test
	void 친구_두_명이_인증했으면_두_사람은_사진과_함께_CERTIFIED이고_나머지는_MISSED다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId);
		uploadJpeg(mockMvc, carol, groupId);

		today(alice, groupId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.canUpload").value(true))
			.andExpect(jsonPath("$.my.status").value("MISSED"))
			.andExpect(jsonPath("$.members[0].status").value("MISSED"))
			.andExpect(jsonPath("$.members[0].certification").isEmpty())
			.andExpect(jsonPath("$.members[1].displayName").value("밥"))
			.andExpect(jsonPath("$.members[1].status").value("CERTIFIED"))
			.andExpect(jsonPath("$.members[1].certification.membershipId").value(bobMembershipId))
			.andExpect(jsonPath("$.members[1].certification.photoUrl")
				.value(matchesPattern("^/api/certifications/\\d+/photo$")))
			.andExpect(jsonPath("$.members[2].status").value("CERTIFIED"))
			.andExpect(jsonPath("$.members[2].certification.membershipId").value(carolMembershipId));
	}

	@Test
	void 어제의_인증은_오늘_화면에_나오지_않는다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId);
		clock.setToday(TODAY.plusDays(1));

		today(bob, groupId)
			.andExpect(jsonPath("$.date").value("2026-11-27"))
			.andExpect(jsonPath("$.canUpload").value(true))
			.andExpect(jsonPath("$.my.status").value("MISSED"))
			.andExpect(jsonPath("$.my.certification").isEmpty());
	}

	// 한국 시간 자정 경계: 23:59:59의 인증은 그날 것이고, 0시가 되면 새 날이다.
	@Test
	void 자정_직전에_인증하고_한국_시간_0시가_되면_새_날짜의_미인증으로_바뀐다() throws Exception {
		clock.set(LocalDateTime.of(2026, 11, 26, 23, 59, 59));
		uploadJpeg(mockMvc, bob, groupId);
		today(bob, groupId).andExpect(jsonPath("$.date").value("2026-11-26"))
			.andExpect(jsonPath("$.my.status").value("CERTIFIED"));

		clock.set(LocalDateTime.of(2026, 11, 27, 0, 0, 0));
		today(bob, groupId)
			.andExpect(jsonPath("$.date").value("2026-11-27"))
			.andExpect(jsonPath("$.canUpload").value(true))
			.andExpect(jsonPath("$.my.status").value("MISSED"));
	}

	// US2 시나리오 6: 기간이 아니면 올릴 수 없다.
	@Test
	void 시작_전_그룹은_UPCOMING이고_올릴_수_없으며_대상_아님이다() throws Exception {
		long upcoming = id(createGroup(mockMvc, alice, "다음 주 운동", "2026-11-28", "2026-12-05", 1000, null));

		today(alice, upcoming)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.phase").value("UPCOMING"))
			.andExpect(jsonPath("$.canUpload").value(false))
			.andExpect(jsonPath("$.my.status").value("NOT_APPLICABLE"));
	}

	@Test
	void 종료_다음_날은_GRACE이고_올릴_수_없으며_대상_아님이다() throws Exception {
		clock.setToday(LocalDate.of(2026, 12, 10));

		today(alice, groupId)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.date").value("2026-12-10"))
			.andExpect(jsonPath("$.phase").value("GRACE"))
			.andExpect(jsonPath("$.canUpload").value(false))
			.andExpect(jsonPath("$.my.status").value("NOT_APPLICABLE"))
			.andExpect(jsonPath("$.members[1].status").value("NOT_APPLICABLE"));
	}

	@Test
	void 종료일에는_아직_올릴_수_있다() throws Exception {
		clock.set(LocalDateTime.of(2026, 12, 9, 23, 59, 59));

		today(alice, groupId).andExpect(jsonPath("$.phase").value("ACTIVE")).andExpect(jsonPath("$.canUpload").value(true));
	}

	@Test
	void 구성원이_아니면_403이다() throws Exception {
		today(dave, groupId).andExpect(status().isForbidden()).andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 없는_그룹은_404다() throws Exception {
		today(alice, 999_999).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void 로그인하지_않으면_401이다() throws Exception {
		mockMvc.perform(get("/api/groups/{groupId}/today", groupId))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

}
