package com.jaksim.realtime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.awaitility.Awaitility.await;

import java.io.IOException;
import java.time.Duration;
import java.util.List;
import java.util.Set;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Consumer;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 그룹별 연결 목록(contracts/api.md "실시간 알림 (SSE)").
 * 실제 연결 대신 보낸 글자를 모아 두는 SseEmitter를 끼워서, 무엇이 어느 연결로 가는지 본다.
 * ping 간격은 짧게(50ms) 줄여 30초를 기다리지 않는다.
 */
class GroupEventHubTest {

	static final String RETRY = "retry: 2000\n\n";
	static final String CHANGED = "event: changed\ndata:\n\n";
	static final String PING = ": ping\n\n";

	GroupEventHub hub = new GroupEventHub(Duration.ofHours(1), Duration.ofMinutes(30));

	@AfterEach
	void tearDown() {
		hub.shutdown();
	}

	@Test
	void 연결하자마자_retry_2000을_보낸다() {
		RecordingEmitter emitter = new RecordingEmitter();

		hub.register(1L, emitter);

		assertThat(emitter.text()).isEqualTo(RETRY);
		assertThat(hub.connectionCount(1L)).isEqualTo(1);
	}

	@Test
	void changed는_그_그룹의_연결에만_간다() {
		RecordingEmitter a1 = new RecordingEmitter();
		RecordingEmitter a2 = new RecordingEmitter();
		RecordingEmitter b = new RecordingEmitter();
		hub.register(1L, a1);
		hub.register(1L, a2);
		hub.register(2L, b);

		hub.publishChanged(1L);

		await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
			assertThat(a1.text()).isEqualTo(RETRY + CHANGED);
			assertThat(a2.text()).isEqualTo(RETRY + CHANGED);
		});
		// 같은 일꾼이 순서대로 보내므로, 뒤에 맡긴 그룹 2의 알림이 도착했다면 그룹 1의 처리는 이미 끝났다.
		RecordingEmitter b2 = new RecordingEmitter();
		hub.register(3L, b2);
		hub.publishChanged(3L);
		await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> assertThat(b2.text()).endsWith(CHANGED));
		assertThat(b.text()).isEqualTo(RETRY);
	}

	@Test
	void 연결이_없는_그룹에_알려도_아무_일이_없다() {
		assertThatCode(() -> hub.publishChanged(99L)).doesNotThrowAnyException();
	}

	@Test
	void 보내다_실패한_연결은_목록에서_빠지고_다른_연결은_계속_받는다() {
		FailingEmitter broken = new FailingEmitter(new IOException("끊어짐"));
		broken.failAfter = 1; // retry는 보내지고 다음 전송부터 실패한다.
		RecordingEmitter healthy = new RecordingEmitter();
		hub.register(1L, broken);
		hub.register(1L, healthy);
		assertThat(hub.connectionCount(1L)).isEqualTo(2);

		hub.publishChanged(1L);

		await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
			assertThat(healthy.text()).isEqualTo(RETRY + CHANGED);
			assertThat(hub.connectionCount(1L)).isEqualTo(1);
		});
		assertThat(broken.completedWithError).isTrue();
	}

	@Test
	void 이미_닫힌_연결이_예외를_던져도_다른_연결은_받는다() {
		FailingEmitter closed = new FailingEmitter(new IllegalStateException("이미 끝난 연결"));
		closed.failAfter = 1;
		RecordingEmitter healthy = new RecordingEmitter();
		hub.register(1L, closed);
		hub.register(1L, healthy);

		hub.publishChanged(1L);

		await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
			assertThat(healthy.text()).isEqualTo(RETRY + CHANGED);
			assertThat(hub.connectionCount(1L)).isEqualTo(1);
		});
	}

	@Test
	void 연결하자마자_보내기가_실패하면_목록에_남기지_않는다() {
		FailingEmitter broken = new FailingEmitter(new IOException("끊어짐"));
		hub.register(1L, broken);

		assertThat(hub.connectionCount(1L)).isZero();
		assertThat(broken.completedWithError).isTrue();
	}

	@Test
	void 클라이언트가_닫으면_목록에서_빠진다() {
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(1L, emitter);
		assertThat(hub.connectionCount(1L)).isEqualTo(1);

		emitter.completionCallback.run();

		assertThat(hub.connectionCount(1L)).isZero();
	}

	@Test
	void 전송_오류가_나면_목록에서_빠진다() {
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(1L, emitter);
		assertThat(hub.connectionCount(1L)).isEqualTo(1);

		emitter.errorCallback.accept(new IOException("끊어짐"));

		assertThat(hub.connectionCount(1L)).isZero();
	}

	@Test
	void 시간이_다_되면_연결을_끝내고_목록에서_빠진다() {
		RecordingEmitter emitter = new RecordingEmitter();
		hub.register(1L, emitter);
		assertThat(hub.connectionCount(1L)).isEqualTo(1);

		emitter.timeoutCallback.run();

		assertThat(hub.connectionCount(1L)).isZero();
		assertThat(emitter.completed).isTrue();
	}

	@Test
	void 정해진_간격마다_모든_그룹의_연결에_ping을_보낸다() {
		GroupEventHub fastHub = new GroupEventHub(Duration.ofMillis(50), Duration.ofMinutes(30));
		try {
			RecordingEmitter a = new RecordingEmitter();
			RecordingEmitter b = new RecordingEmitter();
			fastHub.register(1L, a);
			fastHub.register(2L, b);

			await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
				assertThat(a.text()).startsWith(RETRY + PING + PING);
				assertThat(b.text()).startsWith(RETRY + PING + PING);
			});
		}
		finally {
			fastHub.shutdown();
		}
	}

	@Test
	void ping이_실패한_연결은_목록에서_빠진다() {
		GroupEventHub fastHub = new GroupEventHub(Duration.ofMillis(50), Duration.ofMinutes(30));
		try {
			FailingEmitter broken = new FailingEmitter(new IOException("끊어짐"));
			broken.failAfter = 1; // retry는 보내지고 첫 ping부터 실패한다.
			RecordingEmitter healthy = new RecordingEmitter();
			fastHub.register(1L, broken);
			fastHub.register(1L, healthy);

			await().atMost(Duration.ofSeconds(2)).untilAsserted(() -> {
				assertThat(fastHub.connectionCount(1L)).isEqualTo(1);
				assertThat(healthy.text()).contains(PING);
			});
		}
		finally {
			fastHub.shutdown();
		}
	}

	@Test
	void 서버를_끄기_시작하면_열린_연결을_모두_끝낸다() {
		RecordingEmitter a = new RecordingEmitter();
		RecordingEmitter b = new RecordingEmitter();
		hub.register(1L, a);
		hub.register(2L, b);
		hub.start();

		hub.stop();

		assertThat(a.completed).isTrue();
		assertThat(b.completed).isTrue();
		assertThat(hub.connectionCount(1L)).isZero();
		assertThat(hub.connectionCount(2L)).isZero();
		assertThat(hub.isRunning()).isFalse();
	}

	@Test
	void 웹_서버의_정상_종료보다_먼저_멈춘다() {
		// 열린 SSE 요청이 있으면 웹 서버의 정상 종료(SmartLifecycle.DEFAULT_PHASE - 1024)가 최대 30초를 기다린다.
		// 단계 값이 큰 것부터 멈추므로 그보다 커야 한다.
		assertThat(hub.getPhase()).isGreaterThan(org.springframework.context.SmartLifecycle.DEFAULT_PHASE - 1024);
	}

	@Test
	void 일꾼이_멈춘_뒤에_알려도_예외를_던지지_않는다() {
		hub.shutdown();

		assertThatCode(() -> hub.publishChanged(1L)).doesNotThrowAnyException();
	}

	@Test
	void 새_연결의_시간_제한을_설정대로_둔다() {
		SseEmitter emitter = hub.subscribe(1L);

		assertThat(emitter.getTimeout()).isEqualTo(Duration.ofMinutes(30).toMillis());
		assertThat(hub.connectionCount(1L)).isEqualTo(1);
	}

	/** 보낸 글자를 모으고, 연결 끝·오류·시간 초과 콜백을 꺼내 직접 부를 수 있게 한다. */
	static class RecordingEmitter extends SseEmitter {

		final List<String> sent = new CopyOnWriteArrayList<>();

		Runnable completionCallback = () -> {
		};

		Runnable timeoutCallback = () -> {
		};

		Consumer<Throwable> errorCallback = e -> {
		};

		volatile boolean completed;

		volatile boolean completedWithError;

		@Override
		public void send(Set<DataWithMediaType> items) throws IOException {
			StringBuilder text = new StringBuilder();
			items.forEach(item -> text.append(item.getData()));
			sent.add(text.toString());
		}

		@Override
		public synchronized void onCompletion(Runnable callback) {
			this.completionCallback = callback;
		}

		@Override
		public synchronized void onTimeout(Runnable callback) {
			this.timeoutCallback = callback;
		}

		@Override
		public synchronized void onError(Consumer<Throwable> callback) {
			this.errorCallback = callback;
		}

		@Override
		public synchronized void complete() {
			completed = true;
		}

		@Override
		public synchronized void completeWithError(Throwable ex) {
			completedWithError = true;
		}

		String text() {
			return String.join("", sent);
		}

	}

	/** failAfter번 보낸 뒤부터 매번 실패한다(기본 0: 처음부터 실패). */
	static class FailingEmitter extends RecordingEmitter {

		final Exception failure;

		volatile int failAfter;

		FailingEmitter(Exception failure) {
			this.failure = failure;
		}

		@Override
		public void send(Set<DataWithMediaType> items) throws IOException {
			if (sent.size() >= failAfter) {
				if (failure instanceof IOException io) {
					throw io;
				}
				throw (RuntimeException) failure;
			}
			super.send(items);
		}

	}

}
