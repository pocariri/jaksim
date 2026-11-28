package com.jaksim.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationContext;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultMatcher;

@SpringBootTest
@AutoConfigureMockMvc
class SecurityConfigTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	ApplicationContext context;

	/** 로그인 검사를 통과했다는 뜻. 아직 컨트롤러가 없는 주소는 404가 나온다. */
	private static ResultMatcher notBlockedBySecurity() {
		return result -> assertThat(result.getResponse().getStatus()).isNotIn(401, 403);
	}

	@Test
	void 로그인하지_않고_보호된_주소를_부르면_리다이렉트가_아닌_401_JSON이_나간다() throws Exception {
		mockMvc.perform(get("/api/groups").accept(MediaType.TEXT_HTML, MediaType.APPLICATION_JSON))
			.andExpect(status().isUnauthorized())
			.andExpect(header().doesNotExist("Location"))
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"))
			.andExpect(jsonPath("$.message").value("로그인이 필요해요."));
	}

	@Test
	void 로그인하지_않은_POST도_CSRF_403이_아닌_401이다() throws Exception {
		mockMvc.perform(post("/api/groups").contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	@WithMockUser
	void 로그인한_사용자는_보호된_주소를_통과한다() throws Exception {
		mockMvc.perform(get("/api/groups"))
			.andExpect(notBlockedBySecurity());
	}

	@Test
	void API_문서는_로그인_없이_열린다() throws Exception {
		mockMvc.perform(get("/api/v3/api-docs"))
			.andExpect(status().isOk())
			.andExpect(jsonPath("$.openapi").exists());
	}

	@Test
	void Swagger_화면은_로그인_없이_열린다() throws Exception {
		mockMvc.perform(get("/api/swagger-ui/index.html"))
			.andExpect(status().isOk());
		mockMvc.perform(get("/api/swagger-ui"))
			.andExpect(status().is3xxRedirection())
			.andExpect(header().string("Location", org.hamcrest.Matchers.containsString("/api/swagger-ui/index.html")));
		mockMvc.perform(get("/api/v3/api-docs/swagger-config"))
			.andExpect(status().isOk());
	}

	@ParameterizedTest
	// 운영자 주소(/api/admin)는 로그인 대신 X-Admin-Key로 검사한다. 키가 맞으면 로그인 없이 통과하는 것은
	// AdminKeyFilterTest가 확인한다.
	@ValueSource(strings = { "/api/auth/signup", "/api/auth/login" })
	void 가입_로그인_주소는_로그인과_CSRF_토큰_없이_통과한다(String path) throws Exception {
		mockMvc.perform(post(path).contentType(MediaType.APPLICATION_JSON).content("{}"))
			.andExpect(notBlockedBySecurity());
	}

	@Test
	void 비밀번호는_BCrypt로_저장한다() {
		PasswordEncoder passwordEncoder = context.getBean(PasswordEncoder.class);
		String hash = passwordEncoder.encode("password123");

		assertThat(hash).startsWith("$2");
		assertThat(passwordEncoder.matches("password123", hash)).isTrue();
		assertThat(passwordEncoder.matches("wrong-password", hash)).isFalse();
	}

}
