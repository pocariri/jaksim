package com.jaksim.admin;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Nested;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.test.web.servlet.MockMvc;

import com.jaksim.auth.UserRepository;

/** 환경 변수(ADMIN_KEY, DEMO_PASSWORD)가 비어 있을 때. */
class AdminBlankSettingsTest {

	/** ADMIN_KEY가 비어 있으면 운영자 기능은 아무도 쓸 수 없다. 빈 키를 보내도 통과하지 않는다. */
	@Nested
	@SpringBootTest(properties = { "jaksim.admin-key=", "jaksim.demo-password=demo-pass-1234" })
	@AutoConfigureMockMvc
	class AdminKeyBlank {

		@Autowired
		MockMvc mockMvc;

		@Test
		void 키_설정이_비어_있으면_빈_키를_보내도_403이다() throws Exception {
			mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", ""))
				.andExpect(status().isForbidden());
			mockMvc.perform(post("/api/admin/demo-seed")).andExpect(status().isForbidden());
		}

	}

	/** DEMO_PASSWORD가 비어 있으면 시연 계정을 만들지 않고 이유를 알린다. */
	@Nested
	@SpringBootTest(properties = { "jaksim.admin-key=test-admin-key", "jaksim.demo-password=" })
	@AutoConfigureMockMvc
	class DemoPasswordBlank {

		@Autowired
		MockMvc mockMvc;

		@Autowired
		UserRepository userRepository;

		@Test
		void 시연_비밀번호가_비어_있으면_만들지_않고_500과_이유를_준다() throws Exception {
			long before = userRepository.count();

			mockMvc.perform(post("/api/admin/demo-seed").header("X-Admin-Key", "test-admin-key"))
				.andExpect(status().isInternalServerError())
				.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
				.andExpect(jsonPath("$.message").value(org.hamcrest.Matchers.containsString("DEMO_PASSWORD")));

			org.assertj.core.api.Assertions.assertThat(userRepository.count()).isEqualTo(before);
		}

	}

}
