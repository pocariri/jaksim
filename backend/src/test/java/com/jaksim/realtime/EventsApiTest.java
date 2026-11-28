package com.jaksim.realtime;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.signup;
import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.request;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.http.MediaType;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;

import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * GET /api/groups/{groupId}/events (contracts/api.md "실시간 알림 (SSE)").
 * 권한 검사는 다른 그룹 API와 같다: 로그인 안 함 401, 구성원 아님 403, 없는 그룹 404.
 * 브라우저의 EventSource처럼 Accept: text/event-stream 으로 요청한다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class EventsApiTest {

	@Autowired
	MockMvc mockMvc;

	@Autowired
	MutableClock clock;

	@Autowired
	GroupEventHub hub;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession charlie;
	long groupId;

	@BeforeEach
	void setUp() throws Exception {
		// 같은 컨텍스트를 쓰는 다른 테스트 클래스(GroupApiTest 등)는 시작할 때 지우므로 마지막 데이터가 남아 있을 수 있다.
		cleanUp();
		clock.setToday(TestClockConfig.TODAY);
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		charlie = signup(mockMvc, "charlie01", "찰리");
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-26", "2026-12-09", 1000, null);
		groupId = id(group);
		join(mockMvc, bob, inviteCode(group));
	}

	@AfterEach
	void cleanUp() {
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void 구성원은_연결되고_text_event_stream으로_retry_2000을_먼저_받는다() throws Exception {
		MvcResult result = mockMvc
			.perform(get("/api/groups/{groupId}/events", groupId).session(bob).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncStarted())
			.andExpect(status().isOk())
			.andReturn();

		assertThat(result.getResponse().getContentType()).startsWith(MediaType.TEXT_EVENT_STREAM_VALUE);
		assertThat(result.getResponse().getContentAsString()).isEqualTo("retry: 2000\n\n");
		assertThat(hub.connectionCount(groupId)).isEqualTo(1);
	}

	@Test
	void 로그인하지_않으면_401() throws Exception {
		mockMvc.perform(get("/api/groups/{groupId}/events", groupId).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
		assertThat(hub.connectionCount(groupId)).isZero();
	}

	@Test
	void 구성원이_아니면_403이고_연결하지_않는다() throws Exception {
		mockMvc
			.perform(get("/api/groups/{groupId}/events", groupId).session(charlie).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncNotStarted())
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
		assertThat(hub.connectionCount(groupId)).isZero();
	}

	@Test
	void 없는_그룹은_404() throws Exception {
		long missing = groupId + 1000;
		mockMvc.perform(get("/api/groups/{groupId}/events", missing).session(alice).accept(MediaType.TEXT_EVENT_STREAM))
			.andExpect(request().asyncNotStarted())
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"))
			.andExpect(jsonPath("$.message").value("그룹을 찾을 수 없어요."));
		assertThat(hub.connectionCount(missing)).isZero();
	}

}
