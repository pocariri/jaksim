package com.jaksim.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;

import java.time.Duration;
import java.util.concurrent.atomic.AtomicLong;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.transaction.support.TransactionTemplate;

import com.jaksim.realtime.GroupEventHubTest.RecordingEmitter;

/**
 * data-model.md "잠금 규칙" ⑤: changed는 커밋이 끝난 뒤에만 보낸다. 롤백되면 보내지 않는다.
 * 알림은 일꾼 스레드 하나가 순서대로 보내므로, "안 갔다"는 것은 뒤에 맡긴 다른 그룹의 알림(표지)이 도착한 것으로 확인한다.
 */
@SpringBootTest
class GroupChangedListenerTest {

	static final AtomicLong IDS = new AtomicLong(900_000);

	@Autowired
	ApplicationEventPublisher publisher;

	@Autowired
	TransactionTemplate transactionTemplate;

	@Autowired
	GroupEventHub hub;

	@Test
	void 커밋되기_전에는_보내지_않고_커밋된_뒤에_보낸다() {
		long groupId = IDS.incrementAndGet();
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(groupId, emitter);

		transactionTemplate.executeWithoutResult(status -> {
			publisher.publishEvent(new GroupChangedEvent(groupId));
			flush();
			assertThat(emitter.text()).doesNotContain("event: changed");
		});

		await().atMost(Duration.ofSeconds(2)).until(() -> emitter.text().contains("event: changed"));
		assertThat(emitter.text()).isEqualTo("retry: 2000\n\nevent: changed\ndata:\n\n");
	}

	@Test
	void 롤백되면_보내지_않는다() {
		long groupId = IDS.incrementAndGet();
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(groupId, emitter);

		transactionTemplate.executeWithoutResult(status -> {
			publisher.publishEvent(new GroupChangedEvent(groupId));
			status.setRollbackOnly();
		});
		flush();

		assertThat(emitter.text()).isEqualTo("retry: 2000\n\n");
	}

	@Test
	void 예외로_롤백되어도_보내지_않는다() {
		long groupId = IDS.incrementAndGet();
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(groupId, emitter);

		assertThatCode(() -> transactionTemplate.executeWithoutResult(status -> {
			publisher.publishEvent(new GroupChangedEvent(groupId));
			throw new IllegalStateException("실패");
		})).isInstanceOf(IllegalStateException.class);
		flush();

		assertThat(emitter.text()).isEqualTo("retry: 2000\n\n");
	}

	/** 표지 그룹에 알림을 맡기고 도착할 때까지 기다린다. 그 전에 맡긴 알림은 모두 처리된 것이다. */
	private void flush() {
		long marker = IDS.incrementAndGet();
		RecordingEmitter sentinel = new RecordingEmitter();
		hub.register(marker, sentinel);
		hub.publishChanged(marker);
		await().atMost(Duration.ofSeconds(2)).until(() -> sentinel.text().contains("event: changed"));
	}

}
