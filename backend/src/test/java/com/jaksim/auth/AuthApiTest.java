package com.jaksim.auth;

import static com.jaksim.support.ApiSteps.PASSWORD;
import static com.jaksim.support.ApiSteps.signup;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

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
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.test.web.servlet.MockMvc;

import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.TestClockConfig;

@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class AuthApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	UserRepository userRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	PasswordEncoder passwordEncoder;

	@BeforeEach
	void cleanUp() {
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private static String signupJson(String loginId, String password, String displayName) {
		return """
				{"loginId":"%s","password":"%s","displayName":"%s"}
				""".formatted(loginId, password, displayName);
	}

	private static String loginJson(String loginId, String password) {
		return """
				{"loginId":"%s","password":"%s"}
				""".formatted(loginId, password);
	}

	// US1 시나리오 1: 가입하면 계정이 만들어지고 로그인된 상태가 된다.
	@Test
	void 가입하면_201_Me가_오고_같은_세션으로_me를_부르면_로그인된_상태다() throws Exception {
		MockHttpSession session = new MockHttpSession();

		mockMvc.perform(post("/api/auth/signup").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(signupJson("alice01", PASSWORD, "앨리스")))
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.loginId").value("alice01"))
			.andExpect(jsonPath("$.displayName").value("앨리스"));

		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.loginId").value("alice01"))
			.andExpect(jsonPath("$.displayName").value("앨리스"));
	}

	@Test
	void 가입한_시각은_서버_시계로_정한다() throws Exception {
		signup(mockMvc, "alice01", "앨리스");

		User user = userRepository.findByLoginId("alice01").orElseThrow();
		assertThat(user.getCreatedAt()).isEqualTo(TestClockConfig.TODAY.atTime(12, 0));
	}

	// US1 시나리오 2: 이미 쓰이는 아이디로는 가입되지 않는다.
	@Test
	void 이미_쓰이는_아이디로_가입하면_409_LOGIN_ID_TAKEN이다() throws Exception {
		signup(mockMvc, "alice01", "앨리스");

		mockMvc.perform(post("/api/auth/signup")
				.contentType(MediaType.APPLICATION_JSON)
				.content(signupJson("alice01", PASSWORD, "다른사람")))
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("LOGIN_ID_TAKEN"))
			.andExpect(jsonPath("$.message").isNotEmpty());
		assertThat(userRepository.count()).isEqualTo(1);
	}

	@Test
	void 비밀번호는_BCrypt로_저장하고_원래_값은_남기지_않는다() throws Exception {
		signup(mockMvc, "alice01", "앨리스");

		User user = userRepository.findByLoginId("alice01").orElseThrow();
		assertThat(user.getPasswordHash()).startsWith("$2").isNotEqualTo(PASSWORD);
		assertThat(passwordEncoder.matches(PASSWORD, user.getPasswordHash())).isTrue();
	}

	@ParameterizedTest(name = "{0} / {1} / {2}")
	@CsvSource({
			"abc, password123, 앨리스",                      // 아이디 4자 미만
			"abcdefghijklmnopqrstu, password123, 앨리스",    // 아이디 20자 초과
			"Alice01, password123, 앨리스",                  // 대문자
			"alice_01, password123, 앨리스",                 // 영문 소문자·숫자 외의 문자
			"alice01, pass123, 앨리스",                      // 비밀번호 8자 미만
			"alice01, password123, ''",                      // 표시 이름 비어 있음
			"alice01, password123, 열세글자가넘는표시이름이에요",  // 표시 이름 12자 초과
	})
	void 가입_입력_규칙에_맞지_않으면_400이고_한국어_안내가_나온다(String loginId, String password, String displayName)
			throws Exception {
		mockMvc.perform(post("/api/auth/signup")
				.contentType(MediaType.APPLICATION_JSON)
				.content(signupJson(loginId, password, displayName)))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.matchesPattern(".*[가-힣].*")));
		assertThat(userRepository.count()).isZero();
	}

	@Test
	void 맞는_아이디와_비밀번호로_로그인하면_200_Me이고_로그인된_상태다() throws Exception {
		signup(mockMvc, "alice01", "앨리스");
		MockHttpSession session = new MockHttpSession();

		mockMvc.perform(post("/api/auth/login").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginJson("alice01", PASSWORD)))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.loginId").value("alice01"))
			.andExpect(jsonPath("$.displayName").value("앨리스"));

		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.loginId").value("alice01"));
	}

	@ParameterizedTest
	@CsvSource({ "alice01, wrongpassword", "nobody99, password123" })
	void 아이디나_비밀번호가_틀리면_401_BAD_CREDENTIALS이고_로그인되지_않는다(String loginId, String password)
			throws Exception {
		signup(mockMvc, "alice01", "앨리스");
		MockHttpSession session = new MockHttpSession();

		mockMvc.perform(post("/api/auth/login").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginJson(loginId, password)))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("BAD_CREDENTIALS"));

		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isUnauthorized());
	}

	@Test
	void 로그인에_성공하면_세션_id가_바뀐다() throws Exception {
		signup(mockMvc, "alice01", "앨리스");
		MockHttpSession session = new MockHttpSession();
		String before = session.getId();

		mockMvc.perform(post("/api/auth/login").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(loginJson("alice01", PASSWORD)))
			.andExpect(status().isOk());

		assertThat(session.getId()).isNotEqualTo(before);
	}

	@Test
	void 로그아웃하면_204이고_그_뒤_me는_401이다() throws Exception {
		MockHttpSession session = signup(mockMvc, "alice01", "앨리스");

		mockMvc.perform(post("/api/auth/logout").session(session))
			.andExpect(status().isNoContent());

		mockMvc.perform(get("/api/auth/me").session(session))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void 로그인하지_않고_me를_부르면_401이다() throws Exception {
		mockMvc.perform(get("/api/auth/me"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void Spring_Security_기본_로그아웃_주소는_꺼져_있다() throws Exception {
		mockMvc.perform(post("/logout"))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"));
	}

}
