package com.jaksim.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.awaitility.Awaitility.await;

import java.net.http.HttpResponse;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;

import javax.sql.DataSource;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.ApiSteps;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;
import com.zaxxer.hikari.HikariDataSource;

/**
 * 실제 서버(Tomcat)와 실제 DB 연결 풀(HikariCP)로 SSE를 확인한다.
 * DB 연결을 2개로 줄이고 SSE 연결을 그보다 많이 열어도, 다른 요청(가입·로그인)이 DB 연결을 얻는지 본다
 * (quickstart.md 12-2번: 현황판 창을 12개 연 뒤 새 창에서 로그인이 된다). 연결을 얻지 못하면 1초 만에 실패한다.
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT,
		properties = { "spring.datasource.hikari.maximum-pool-size=2",
				"spring.datasource.hikari.connection-timeout=1000" })
@Import(TestClockConfig.class)
class EventsServerTest {

	@LocalServerPort
	int port;

	@Autowired
	MutableClock clock;

	@Autowired
	DataSource dataSource;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	final List<SseClient.Stream> streams = new ArrayList<>();

	SseClient alice;
	SseClient bob;
	long groupId;
	String inviteCode;

	@BeforeEach
	void setUp() {
		clock.setToday(TestClockConfig.TODAY);
		alice = new SseClient(port);
		bob = new SseClient(port);
		assertThat(alice.signup("alice01", "앨리스").statusCode()).isEqualTo(201);
		assertThat(bob.signup("bob01", "밥").statusCode()).isEqualTo(201);
		HttpResponse<String> group = alice.postJson("/api/groups",
				ApiSteps.groupJson("매일 운동", "2026-11-26", "2026-12-09", 1000, null));
		assertThat(group.statusCode()).isEqualTo(201);
		groupId = ApiSteps.id(group.body());
		inviteCode = ApiSteps.inviteCode(group.body());
		assertThat(bob.postJson("/api/groups/join", "{\"inviteCode\":\"%s\"}".formatted(inviteCode)).statusCode())
			.isEqualTo(200);
	}

	@AfterEach
	void cleanUp() {
		streams.forEach(SseClient.Stream::close);
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	private SseClient.Stream open(SseClient client, long id) {
		SseClient.Stream stream = client.openEvents(id);
		streams.add(stream);
		return stream;
	}

	@Test
	void 응답_머리글과_연결_직후_본문() {
		SseClient.Stream stream = open(bob, groupId);

		assertThat(stream.response.statusCode()).isEqualTo(200);
		assertThat(stream.response.headers().firstValue("Content-Type")).hasValueSatisfying(
				type -> assertThat(type).startsWith("text/event-stream"));
		await().atMost(Duration.ofSeconds(3)).until(() -> stream.text().equals("retry: 2000\n\n"));
	}

	@Test
	void SSE_연결이_열려_있어도_DB_연결을_붙잡지_않는다() throws Exception {
		HikariDataSource pool = dataSource.unwrap(HikariDataSource.class);
		assertThat(pool.getMaximumPoolSize()).isEqualTo(2);

		for (int i = 0; i < 6; i++) {
			SseClient.Stream stream = open(i % 2 == 0 ? alice : bob, groupId);
			await().atMost(Duration.ofSeconds(3)).until(() -> stream.text().startsWith("retry: 2000"));
		}

		await().atMost(Duration.ofSeconds(3))
			.untilAsserted(() -> assertThat(pool.getHikariPoolMXBean().getActiveConnections()).isZero());
		// 새 창에서 가입하고(로그인 상태가 된다) 내 그룹 목록을 연다. 둘 다 DB가 필요하다.
		SseClient newcomer = new SseClient(port);
		assertThat(newcomer.signup("newcomer01", "새사람").statusCode()).isEqualTo(201);
		assertThat(newcomer.postJson("/api/auth/login", """
				{"loginId":"newcomer01","password":"password123"}
				""").statusCode()).isEqualTo(200);
		assertThat(newcomer.get("/api/groups").statusCode()).isEqualTo(200);
		assertThat(streams).noneMatch(SseClient.Stream::ended);
	}

	@Test
	void 참여가_커밋되면_그_그룹의_열린_연결에_changed가_흐르고_바로_다시_불러오면_새_구성원이_보인다() {
		SseClient charlie = new SseClient(port);
		charlie.signup("charlie01", "찰리");
		HttpResponse<String> other = charlie.postJson("/api/groups",
				ApiSteps.groupJson("매일 독서", "2026-11-26", "2026-12-09", 1000, null));
		SseClient.Stream mine = open(alice, groupId);
		SseClient.Stream others = open(charlie, ApiSteps.id(other.body()));
		await().atMost(Duration.ofSeconds(3)).until(() -> mine.text().startsWith("retry: 2000"));

		assertThat(charlie.postJson("/api/groups/join", "{\"inviteCode\":\"%s\"}".formatted(inviteCode)).statusCode())
			.isEqualTo(200);

		await().atMost(Duration.ofSeconds(3)).until(() -> mine.text().equals("retry: 2000\n\nevent: changed\ndata:\n\n"));
		HttpResponse<String> detail = alice.get("/api/groups/" + groupId);
		assertThat((Integer) JsonPath.read(detail.body(), "$.memberCount")).isEqualTo(3);
		assertThat(others.text()).isEqualTo("retry: 2000\n\n");
	}

	@Test
	void 구성원이_아니면_403_JSON() {
		SseClient charlie = new SseClient(port);
		charlie.signup("charlie01", "찰리");

		SseClient.Stream stream = open(charlie, groupId);

		assertThat(stream.response.statusCode()).isEqualTo(403);
		await().atMost(Duration.ofSeconds(3)).until(stream::ended);
		assertThat((String) JsonPath.read(stream.text(), "$.code")).isEqualTo("FORBIDDEN");
	}

}
