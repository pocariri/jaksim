package com.jaksim.support;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.Arrays;

import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.ResultActions;

import com.jayway.jsonpath.JsonPath;

/** API 테스트에서 자주 쓰는 단계(가입, 그룹 만들기, 참여, 사진 올리기)를 실제 API로 실행한다. */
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

	/** 그룹에 참여하고 응답 본문(GroupDetail JSON)을 돌려준다. */
	public static String join(MockMvc mockMvc, MockHttpSession session, String inviteCode) throws Exception {
		return mockMvc.perform(post("/api/groups/join").session(session)
				.contentType(MediaType.APPLICATION_JSON)
				.content("{\"inviteCode\":\"%s\"}".formatted(inviteCode)))
			.andExpect(status().isOk())
			.andReturn()
			.getResponse()
			.getContentAsString();
	}

	/** 앞부분이 JPEG 표지(FF D8 FF)인 작은 견본 파일. 형식 판별은 앞부분 바이트만 본다. */
	public static byte[] jpegBytes() {
		byte[] head = { (byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0, 0x10, 'J', 'F', 'I', 'F', 0, 1 };
		byte[] data = Arrays.copyOf(head, 200);
		Arrays.fill(data, head.length, data.length, (byte) 7);
		return data;
	}

	/** multipart의 photo 칸에 파일을 담아 인증을 올린다. */
	public static ResultActions upload(MockMvc mockMvc, MockHttpSession session, long groupId,
			MockMultipartFile photo) throws Exception {
		return mockMvc.perform(multipart("/api/groups/{groupId}/certifications", groupId).file(photo).session(session));
	}

	/** 견본 JPEG로 인증을 올린다. */
	public static ResultActions uploadJpeg(MockMvc mockMvc, MockHttpSession session, long groupId) throws Exception {
		return upload(mockMvc, session, groupId, new MockMultipartFile("photo", "photo.jpg", "image/jpeg", jpegBytes()));
	}

	public static long id(String json) {
		return ((Number) JsonPath.read(json, "$.id")).longValue();
	}

	public static String inviteCode(String json) {
		return JsonPath.read(json, "$.inviteCode");
	}

}
