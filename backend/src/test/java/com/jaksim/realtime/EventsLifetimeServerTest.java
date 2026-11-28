package com.jaksim.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.time.Duration;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.ApiSteps;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 실제 서버에서 연결의 수명: ping, 시간 제한, 클라이언트가 닫은 연결 정리.
 * 30초·30분을 기다리지 않도록 ping 간격 200ms, 시간 제한 1.5초로 줄인다(운영 기본값은 30초, 30분).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "jaksim.events.ping-interval=200ms", "jaksim.events.timeout=1500ms" })
@Import(TestClockConfig.class)
class EventsLifetimeServerTest {

	@LocalServerPort
	int port;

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

	SseClient alice;
	long groupId;

	@BeforeEach
	void setUp() {
		clock.setToday(TestClockConfig.TODAY);
		alice = new SseClient(port);
		alice.signup("alice01", "앨리스");
		HttpResponse<String> group = alice.postJson("/api/groups",
				ApiSteps.groupJson("매일 운동", "2026-11-26", "2026-12-09", 1000, null));
		groupId = ApiSteps.id(group.body());
	}

	@AfterEach
	void cleanUp() {
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void 정해진_간격마다_ping_주석_줄이_흐른다() {
		try (SseClient.Stream stream = alice.openEvents(groupId)) {
			await().atMost(Duration.ofSeconds(3))
				.until(() -> stream.text().startsWith("retry: 2000\n\n: ping\n\n: ping\n\n"));
		}
	}

	@Test
	void 시간_제한이_지나면_서버가_연결을_닫고_목록에서_뺀다() {
		try (SseClient.Stream stream = alice.openEvents(groupId)) {
			await().atMost(Duration.ofSeconds(2)).until(() -> hub.connectionCount(groupId) == 1);

			await().atMost(Duration.ofSeconds(5)).until(stream::ended);
			await().atMost(Duration.ofSeconds(2)).until(() -> hub.connectionCount(groupId) == 0);
		}
	}

	@Test
	void 클라이언트가_닫은_연결은_다음_전송에서_목록에서_빠진다() {
		SseClient.Stream stream = alice.openEvents(groupId);
		await().atMost(Duration.ofSeconds(2)).until(() -> hub.connectionCount(groupId) == 1);

		stream.close();

		// 시간 제한(1.5초)보다 먼저 빠져야 한다. ping 전송이 실패하는 것으로 알아챈다.
		await().atMost(Duration.ofMillis(1400)).until(() -> hub.connectionCount(groupId) == 0);
	}

}
