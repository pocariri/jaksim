package com.jaksim.common;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.MediaType;
import org.springframework.security.test.context.support.WithMockUser;
import org.springframework.test.web.servlet.MockMvc;

@SpringBootTest
@AutoConfigureMockMvc
@WithMockUser
class GlobalExceptionHandlerTest {

	@Autowired
	MockMvc mockMvc;

	@Test
	void ApiException은_오류_코드의_HTTP_상태와_code_message로_나간다() throws Exception {
		mockMvc.perform(get("/api/test-errors/not-found"))
			.andExpect(status().isNotFound())
			.andExpect(content().contentTypeCompatibleWith(MediaType.APPLICATION_JSON))
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.message").value(ErrorCode.NOT_FOUND.getMessage()));
	}

	@Test
	void ApiException에_따로_준_문장이_message로_나간다() throws Exception {
		mockMvc.perform(get("/api/test-errors/forbidden"))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"))
			.andExpect(jsonPath("$.message").value("방장만 할 수 있어요."));
	}

	@Test
	void 입력_검증_실패는_400이고_검증_문장이_message로_나간다() throws Exception {
		mockMvc.perform(post("/api/test-errors/validate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"name\":\"\"}"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value("이름을 입력해 주세요."));
	}

	@Test
	void 읽을_수_없는_JSON은_400이다() throws Exception {
		mockMvc.perform(post("/api/test-errors/validate")
				.contentType(MediaType.APPLICATION_JSON)
				.content("{not json"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(ErrorCode.INVALID_INPUT.getMessage()));
	}

	@Test
	void 형식이_틀린_요청_값은_400이다() throws Exception {
		mockMvc.perform(get("/api/test-errors/number").param("value", "abc"))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 파일_크기_초과는_413이다() throws Exception {
		mockMvc.perform(get("/api/test-errors/too-large"))
			.andExpect(status().isPayloadTooLarge())
			.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"))
			.andExpect(jsonPath("$.message").value(ErrorCode.FILE_TOO_LARGE.getMessage()));
	}

	@Test
	void 처리하지_못한_예외는_500이고_내부_메시지를_내보내지_않는다() throws Exception {
		mockMvc.perform(get("/api/test-errors/boom"))
			.andExpect(status().isInternalServerError())
			.andExpect(jsonPath("$.code").value("INTERNAL_ERROR"))
			.andExpect(jsonPath("$.message").value(ErrorCode.INTERNAL_ERROR.getMessage()));
	}

	@Test
	void 없는_주소는_404_JSON이다() throws Exception {
		mockMvc.perform(get("/api/no-such-path"))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

}
