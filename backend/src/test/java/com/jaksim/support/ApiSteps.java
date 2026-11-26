package com.jaksim.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jayway.jsonpath.JsonPath;

/** API 테스트에서 자주 쓰는 단계(가입, 그룹 만들기, 참여)를 실제 API로 실행한다. */
public final class ApiSteps {

	public static final String PASSWORD = "password123";

	private ApiSteps() {
	}

	/** 가입하고, 로그인된 세션을 돌려준다. */
	public static MockHttpSession signup(MockMvc mockMvc, String loginId, String displayName) throws Exception {
		MockHttpSession session = new MockHttpSession();
		mockMvc.perform(post("/api/auth/signup").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("""
						{"loginId":"%s","password":"%s","displayName":"%s"}
						""".formatted(loginId, PASSWORD, displayName)))
			.andExpect(status().isCreated());
		return session;
	}

	/** 그룹을 만들고 응답 본문(GroupDetail JSON)을 돌려준다. fineCap이 null이면 null로 보낸다. */
	public static String createGroup(MockMvc mockMvc, MockHttpSession session, String goal, String startDate,
			String endDate, int dailyFine, Integer fineCap) throws Exception {
		MvcResult result = mockMvc.perform(post("/api/groups").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content(groupJson(goal, startDate, endDate, dailyFine, fineCap)))
			.andExpect(status().isCreated())
			.andReturn();
		return result.getResponse().getContentAsString();
	}

	public static String groupJson(String goal, String startDate, String endDate, Object dailyFine, Integer fineCap) {
		return """
				{"goal":"%s","startDate":"%s","endDate":"%s","dailyFine":%s,"fineCap":%s}
				""".formatted(goal, startDate, endDate, dailyFine, fineCap);
	}

	public static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}

	public static String inviteCode(String json) {
		return JsonPath.read(json, "$.inviteCode");
	}

}
