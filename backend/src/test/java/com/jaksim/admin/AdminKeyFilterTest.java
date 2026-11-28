package com.jaksim.admin;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.net.URI;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;

/**
 * 운영자 키 검사(contracts/api.md "운영자"): X-Admin-Key가 ADMIN_KEY와 같아야 한다. 다르면 403.
 * 테스트용 키는 비밀이 아닌 아무 값이다.
 */
@SpringBootTest(properties = { "jaksim.admin-key=" + AdminKeyFilterTest.KEY })
@AutoConfigureMockMvc
class AdminKeyFilterTest {

	static final String KEY = "test-admin-key";

	@Autowired
	MockMvc mockMvc;

	@Test
	void 키가_없으면_403이다() throws Exception {
		mockMvc.perform(post("/api/admin/demo-seed"))
			.andExpect(status().isForbidden())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.message").isString());
	}

	@Test
	void 키가_틀리면_403이다() throws Exception {
		mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", "wrong-key"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 키의_앞부분만_맞아도_403이다() throws Exception {
		mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", KEY + "x"))
			.andExpect(status().isForbidden());
		mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", KEY.substring(0, 5)))
			.andExpect(status().isForbidden());
	}

	@Test
	void 없는_운영자_주소도_키가_없으면_403이다() throws Exception {
		mockMvc.perform(get("/api/admin/anything")).andExpect(status().isForbidden());
	}

	@Test
	void 주소의_글자를_퍼센트_부호로_바꿔도_키_검사를_피할_수_없다() throws Exception {
		int status = mockMvc.perform(post(URI.create("/api/%61dmin/demo-seed")))
			.andReturn()
			.getResponse()
			.getStatus();

		assertThat(status).isEqualTo(403);
	}

	@Test
	void 키가_맞으면_로그인_없이_통과한다() throws Exception {
		// 시연 비밀번호가 없는 설정이라 시연 데이터는 만들지 못하지만, 키 검사와 로그인 검사는 통과했다.
		int status = mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", KEY))
			.andReturn()
			.getResponse()
			.getStatus();

		assertThat(status).isNotIn(401, 403);
	}

	@Test
	void 운영자_주소가_아니면_키를_보지_않는다() throws Exception {
		mockMvc.perform(get("/api/auth/me")).andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		mockMvc.perform(get("/api/v3/api-docs")).andExpect(status().isOk());
	}

}
