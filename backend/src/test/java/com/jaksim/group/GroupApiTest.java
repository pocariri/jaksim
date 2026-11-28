package com.jaksim.group;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.groupJson;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.signup;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;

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
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/** 고정 시계 기준 오늘 = 2026-11-26. */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class GroupApiTest {

	static final LocalDate TODAY = TestClockConfig.TODAY;
	static final String KOREAN = ".*[가-힣].*";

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

	MockHttpSession alice;

	@BeforeEach
	void setUp() throws Exception {
		clock.setToday(TODAY);
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		alice = signup(mockMvc, "alice01", "앨리스");
	}

	private ResultActions postGroup(MockHttpSession session, String json) throws Exception {
		return mockMvc.perform(post("/api/groups").session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content(json));
	}

	private ResultActions join(MockHttpSession session, String code) throws Exception {
		return mockMvc.perform(post("/api/groups/join").session(session)
			.contentType(MediaType.APPLICATION_JSON)
			.content("{\"inviteCode\":\"%s\"}".formatted(code)));
	}

	private String twoWeekGroup(MockHttpSession session) throws Exception {
		return createGroup(mockMvc, session, "매일 운동", "2026-11-26", "2026-12-09", 1000, null);
	}

	// ---- 그룹 만들기 ----

	// US1 시나리오 3: 그룹이 만들어지고 만든 사람이 방장이 되며 초대 코드가 나온다.
	@Test
	void 그룹을_만들면_201_GroupDetail이고_만든_사람이_방장이며_초대_코드가_나온다() throws Exception {
		postGroup(alice, groupJson("매일 운동", "2026-11-26", "2026-12-09", 1000, null))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.goal").value("매일 운동"))
			.andExpect(jsonPath("$.startDate").value("2026-11-26"))
			.andExpect(jsonPath("$.endDate").value("2026-12-09"))
			.andExpect(jsonPath("$.phase").value("ACTIVE"))
			.andExpect(jsonPath("$.myRole").value("OWNER"))
			.andExpect(jsonPath("$.memberCount").value(1))
			.andExpect(jsonPath("$.dailyFine").value(1000))
			.andExpect(content().string(containsString("\"fineCap\":null")))
			.andExpect(jsonPath("$.inviteCode").value(matchesPattern("^[A-Z0-9]{8}$")))
			.andExpect(jsonPath("$.members", hasSize(1)))
			.andExpect(jsonPath("$.members[0].membershipId").isNumber())
			.andExpect(jsonPath("$.members[0].displayName").value("앨리스"))
			.andExpect(jsonPath("$.members[0].role").value("OWNER"))
			.andExpect(jsonPath("$.members[0].joinedDate").value("2026-11-26"));
	}

	@Test
	void 상한을_정하면_그대로_나온다_상한이_하루_벌금과_같아도_된다() throws Exception {
		postGroup(alice, groupJson("매일 운동", "2026-11-26", "2026-12-09", 1000, 1000))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.fineCap").value(1000));
	}

	@Test
	void 시작일이_뒤인_그룹은_UPCOMING이고_종료일이_시작일과_같아도_된다() throws Exception {
		postGroup(alice, groupJson("하루 도전", "2026-11-30", "2026-11-30", 500, null))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.phase").value("UPCOMING"));
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
			"시작일이 어제          | 매일 운동 | 2026-11-25 | 2026-12-09 | 1000 | ",
			"종료일이 시작일보다 앞 | 매일 운동 | 2026-11-28 | 2026-11-27 | 1000 | ",
			"하루 벌금 0            | 매일 운동 | 2026-11-26 | 2026-12-09 | 0    | ",
			"하루 벌금 음수         | 매일 운동 | 2026-11-26 | 2026-12-09 | -100 | ",
			"상한이 하루 벌금보다 작음 | 매일 운동 | 2026-11-26 | 2026-12-09 | 1000 | 999",
			"목표가 빈칸            | ' '       | 2026-11-26 | 2026-12-09 | 1000 | ",
			"목표가 50자 초과       | 가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가나다라마바사아자차가 | 2026-11-26 | 2026-12-09 | 1000 | ",
	})
	void 그룹_입력_규칙에_맞지_않으면_400이고_한국어_안내가_나오며_그룹이_생기지_않는다(String caseName, String goal,
			String startDate, String endDate, int dailyFine, Integer fineCap) throws Exception {
		postGroup(alice, groupJson(goal, startDate, endDate, dailyFine, fineCap))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
		assertThat(betGroupRepository.count()).isZero();
	}

	@Test
	void 날짜나_하루_벌금이_없으면_400이다() throws Exception {
		postGroup(alice, "{\"goal\":\"매일 운동\",\"dailyFine\":1000}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
		postGroup(alice, "{\"goal\":\"매일 운동\",\"startDate\":\"2026-11-26\",\"endDate\":\"2026-12-09\"}")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
	}

	@Test
	void 초대_코드는_영문_대문자와_숫자를_섞은_8자리이고_그룹마다_다르다() throws Exception {
		Set<String> codes = new HashSet<>();
		for (int i = 0; i < 15; i++) {
			String code = inviteCode(twoWeekGroup(alice));
			assertThat(code).matches("^[A-Z0-9]{8}$").containsPattern("[A-Z]").containsPattern("[0-9]");
			codes.add(code);
		}
		assertThat(codes).hasSize(15);
	}

	// ---- 참여 ----

	// US1 시나리오 4 + Independent Test: 다른 사용자가 초대 코드로 들어오면 구성원 목록에 두 사람이 보인다.
	@Test
	void 초대_코드로_참여하면_200_GroupDetail이고_구성원_목록에_두_사람이_보인다() throws Exception {
		String group = twoWeekGroup(alice);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");

		join(bob, inviteCode(group))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id(group)))
			.andExpect(jsonPath("$.myRole").value("MEMBER"))
			.andExpect(jsonPath("$.memberCount").value(2))
			.andExpect(jsonPath("$.inviteCode").value(inviteCode(group)));

		mockMvc.perform(get("/api/groups/{id}", id(group)).session(alice))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.myRole").value("OWNER"))
			.andExpect(jsonPath("$.members[*].displayName", containsInAnyOrder("앨리스", "밥")))
			.andExpect(jsonPath("$.members[?(@.displayName == '밥')].role").value("MEMBER"))
			.andExpect(jsonPath("$.members[?(@.displayName == '밥')].joinedDate").value("2026-11-26"));
	}

	// US1 시나리오 5: 없는 초대 코드는 참여되지 않고 안내가 나온다.
	@Test
	void 없는_초대_코드로_참여하면_404_INVITE_CODE_NOT_FOUND이다() throws Exception {
		twoWeekGroup(alice);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");

		join(bob, "ZZZZ9999")
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("INVITE_CODE_NOT_FOUND"))
			.andExpect(jsonPath("$.message").value("초대 코드가 올바르지 않아요."));
		assertThat(membershipRepository.count()).isEqualTo(1);
	}

	@ParameterizedTest(name = "{0}")
	@CsvSource(delimiter = '|', value = {
			"소문자로 보냄          | ''   | ''   | true",
			"앞뒤에 공백을 붙여 보냄 | ' '  | '  ' | false",
			"소문자에 앞뒤 공백     | '  ' | ' '  | true",
	})
	void 초대_코드는_앞뒤_공백을_없애고_대문자로_바꿔서_찾는다(String caseName, String before, String after,
			boolean lowerCase) throws Exception {
		String group = twoWeekGroup(alice);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");
		String code = inviteCode(group);
		String sent = before + (lowerCase ? code.toLowerCase() : code) + after;

		join(bob, sent)
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.id").value(id(group)))
			.andExpect(jsonPath("$.myRole").value("MEMBER"))
			.andExpect(jsonPath("$.memberCount").value(2))
			.andExpect(jsonPath("$.inviteCode").value(code));
	}

	@Test
	void 초대_코드가_비어_있으면_400이다() throws Exception {
		join(alice, "")
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
	}

	@Test
	void 이미_구성원이면_다시_참여해도_중복_없이_200이다() throws Exception {
		String group = twoWeekGroup(alice);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");
		join(bob, inviteCode(group)).andExpect(status().isOk());

		join(bob, inviteCode(group))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.myRole").value("MEMBER"))
			.andExpect(jsonPath("$.memberCount").value(2));
		join(alice, inviteCode(group))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.myRole").value("OWNER"))
			.andExpect(jsonPath("$.memberCount").value(2));
		assertThat(membershipRepository.count()).isEqualTo(2);
	}

	@Test
	void 종료일에는_참여할_수_있다() throws Exception {
		String group = createGroup(mockMvc, alice, "짧은 도전", "2026-11-26", "2026-11-28", 1000, null);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");
		clock.setToday(LocalDate.of(2026, 11, 28));

		join(bob, inviteCode(group))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.members[?(@.displayName == '밥')].joinedDate").value("2026-11-28"));
	}

	@Test
	void 종료일이_지난_그룹에_참여하면_409이다() throws Exception {
		String group = createGroup(mockMvc, alice, "짧은 도전", "2026-11-26", "2026-11-28", 1000, null);
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");
		clock.setToday(LocalDate.of(2026, 11, 29));

		join(bob, inviteCode(group))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("GROUP_ENDED"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
		assertThat(membershipRepository.count()).isEqualTo(1);
	}

	@Test
	void 구성원이_19명이면_참여할_수_있고_20명이_찬_그룹에_참여하면_409이다() throws Exception {
		String group = twoWeekGroup(alice);
		addMembers(id(group), 18); // 방장 포함 19명
		MockHttpSession twentieth = signup(mockMvc, "member20", "스무째");
		join(twentieth, inviteCode(group))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.memberCount").value(20));

		MockHttpSession late = signup(mockMvc, "late01", "늦은사람");
		join(late, inviteCode(group))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("GROUP_FULL"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
		assertThat(membershipRepository.count()).isEqualTo(20);
	}

	private void addMembers(long groupId, int count) {
		BetGroup group = betGroupRepository.findById(groupId).orElseThrow();
		LocalDateTime now = LocalDateTime.now(clock);
		for (int i = 0; i < count; i++) {
			User user = userRepository.save(new User("extra" + i, "$2a$hash", "구성원" + i, now));
			membershipRepository.save(new Membership(group, user, MemberRole.MEMBER, now, now.toLocalDate()));
		}
	}

	// ---- 상세, 목록, 권한 ----

	@Test
	void 구성원이_아닌_사용자가_그룹_상세를_보면_403이다() throws Exception {
		String group = twoWeekGroup(alice);
		MockHttpSession stranger = signup(mockMvc, "stranger1", "남");

		mockMvc.perform(get("/api/groups/{id}", id(group)).session(stranger))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.message").value(matchesPattern(KOREAN)));
	}

	@Test
	void 없는_그룹의_상세는_404이다() throws Exception {
		mockMvc.perform(get("/api/groups/{id}", 999999).session(alice))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	// US1 시나리오 6: 로그인하지 않은 사용자가 그룹 화면에 들어오면 로그인 화면으로 보낸다
	// (백엔드는 401 JSON을 주고, 화면이 그것을 보고 로그인 화면으로 보낸다).
	@Test
	void 로그인하지_않고_그룹_상세나_목록을_부르면_401이다() throws Exception {
		String group = twoWeekGroup(alice);

		mockMvc.perform(get("/api/groups/{id}", id(group)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/groups"))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void 내_그룹_목록에는_내가_속한_그룹만_나온다() throws Exception {
		MockHttpSession bob = signup(mockMvc, "bob01", "밥");
		String a = createGroup(mockMvc, alice, "앨리스 그룹", "2026-11-26", "2026-12-09", 1000, null);
		String b = createGroup(mockMvc, bob, "밥 그룹", "2026-11-27", "2026-12-10", 500, 3000);
		createGroup(mockMvc, bob, "밥 혼자", "2026-11-26", "2026-12-09", 500, null);
		join(alice, inviteCode(b)).andExpect(status().isOk());

		mockMvc.perform(get("/api/groups").session(alice))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(2)))
			.andExpect(jsonPath("$[*].goal", containsInAnyOrder("앨리스 그룹", "밥 그룹")))
			.andExpect(jsonPath("$[?(@.goal == '앨리스 그룹')].myRole").value("OWNER"))
			.andExpect(jsonPath("$[?(@.goal == '밥 그룹')].myRole").value("MEMBER"))
			.andExpect(jsonPath("$[?(@.goal == '밥 그룹')].memberCount").value(2))
			.andExpect(jsonPath("$[?(@.goal == '밥 그룹')].phase").value("UPCOMING"))
			.andExpect(jsonPath("$[?(@.goal == '밥 그룹')].startDate").value("2026-11-27"))
			.andExpect(jsonPath("$[?(@.goal == '밥 그룹')].endDate").value("2026-12-10"))
			.andExpect(jsonPath("$[?(@.goal == '앨리스 그룹')].id").value((int) id(a)));

		MockHttpSession carol = signup(mockMvc, "carol01", "캐롤");
		mockMvc.perform(get("/api/groups").session(carol))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$", hasSize(0)));
	}

	@ParameterizedTest(name = "{0} → {1}")
	@CsvSource({ "2026-11-26, UPCOMING", "2026-11-27, ACTIVE", "2026-11-28, ACTIVE", "2026-11-29, GRACE",
			"2026-11-30, CLOSED" })
	void phase는_서버_시계의_오늘에_따라_바뀐다(LocalDate today, String phase) throws Exception {
		String group = createGroup(mockMvc, alice, "짧은 도전", "2026-11-27", "2026-11-28", 1000, null);
		clock.setToday(today);

		mockMvc.perform(get("/api/groups/{id}", id(group)).session(alice))
			.andExpect(jsonPath("$.phase").value(phase));
		mockMvc.perform(get("/api/groups").session(alice))
			.andExpect(jsonPath("$[0].phase").value(phase));
	}

}
