package com.jaksim.realtime;

import java.time.Duration;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.CopyOnWriteArraySet;
import java.util.concurrent.Executors;
import java.util.concurrent.RejectedExecutionException;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;

import jakarta.annotation.PreDestroy;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.SmartLifecycle;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.servlet.mvc.method.annotation.ResponseBodyEmitter.DataWithMediaType;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

/**
 * 그룹별 SSE 연결 목록(contracts/api.md "실시간 알림 (SSE)", research.md 5번).
 * <ul>
 * <li>연결 직후 {@code retry: 2000}을 보낸다.</li>
 * <li>정해진 간격(기본 30초)마다 모든 연결에 주석 줄 {@code : ping}을 보낸다.</li>
 * <li>{@link #publishChanged(Long)}는 그 그룹의 연결에만 {@code event: changed}(본문 없음)를 보낸다.</li>
 * <li>닫힌 연결(클라이언트가 닫음, 전송 오류, 시간 초과)은 목록에서 뺀다. 한 연결의 실패는 다른 연결에 영향을 주지 않는다.</li>
 * </ul>
 * 전송은 요청 스레드가 아니라 이 클래스의 일꾼 스레드 하나가 한다. 느린 연결이 인증 올리기 같은 요청(과 그 DB 연결)을
 * 붙잡지 않게 하고, 같은 연결에 보내는 순서를 지키기 위해서다. 이 클래스는 DB를 쓰지 않는다.
 */
@Component
public class GroupEventHub implements SmartLifecycle {

	private static final Logger log = LoggerFactory.getLogger(GroupEventHub.class);

	// EventSource는 data 줄이 없는 이벤트를 버리므로 빈 data 줄을 붙인다(브라우저에는 빈 문자열로 전달된다).
	static final String RETRY = "retry: 2000\n\n";
	static final String CHANGED = "event: changed\ndata:\n\n";
	static final String PING = ": ping\n\n";

	private final Map<Long, Set<SseEmitter>> connections = new ConcurrentHashMap<>();
	private final Duration timeout;
	private final ScheduledExecutorService sender;
	private volatile boolean running;

	public GroupEventHub(@Value("${jaksim.events.ping-interval:30s}") Duration pingInterval,
			@Value("${jaksim.events.timeout:30m}") Duration timeout) {
		this.timeout = timeout;
		this.sender = Executors.newSingleThreadScheduledExecutor(runnable -> {
			Thread thread = new Thread(runnable, "group-events");
			thread.setDaemon(true);
			return thread;
		});
		long ping = pingInterval.toMillis();
		this.sender.scheduleAtFixedRate(this::pingAll, ping, ping, TimeUnit.MILLISECONDS);
	}

	/** 그룹의 새 연결을 만들어 목록에 넣는다. 권한 검사는 부르는 쪽이 먼저 한다. */
	public SseEmitter subscribe(Long groupId) {
		SseEmitter emitter = new SseEmitter(timeout.toMillis());
		register(groupId, emitter);
		return emitter;
	}

	void register(Long groupId, SseEmitter emitter) {
		connections.computeIfAbsent(groupId, id -> new CopyOnWriteArraySet<>()).add(emitter);
		emitter.onCompletion(() -> remove(groupId, emitter));
		emitter.onError(e -> remove(groupId, emitter));
		emitter.onTimeout(() -> {
			remove(groupId, emitter);
			emitter.complete();
		});
		send(groupId, emitter, RETRY);
	}

	/** 그 그룹의 열린 연결에 changed를 보낸다. 곧바로 돌아오고, 전송은 일꾼 스레드가 한다. */
	public void publishChanged(Long groupId) {
		try {
			sender.execute(() -> sendToGroup(groupId, CHANGED));
		}
		catch (RejectedExecutionException e) {
			// 서버를 끄는 중이다. 알림은 버린다(부른 쪽의 커밋은 이미 끝났으므로 실패시키지 않는다).
			log.debug("서버를 끄는 중이라 그룹 {}의 알림을 보내지 않는다", groupId);
		}
	}

	void pingAll() {
		connections.keySet().forEach(groupId -> sendToGroup(groupId, PING));
	}

	public int connectionCount(Long groupId) {
		Set<SseEmitter> emitters = connections.get(groupId);
		return emitters == null ? 0 : emitters.size();
	}

	private void sendToGroup(Long groupId, String text) {
		Set<SseEmitter> emitters = connections.get(groupId);
		if (emitters == null) {
			return;
		}
		emitters.forEach(emitter -> send(groupId, emitter, text));
	}

	private void send(Long groupId, SseEmitter emitter, String text) {
		try {
			emitter.send(Set.of(new DataWithMediaType(text, MediaType.TEXT_PLAIN)));
		}
		catch (Exception e) {
			// 끊어진 연결이다. 목록에서 빼고 연결을 끝낸다. 다른 연결과 부른 쪽에는 알리지 않는다.
			log.debug("그룹 {}의 SSE 연결에 보내지 못해 닫는다: {}", groupId, e.toString());
			remove(groupId, emitter);
			try {
				emitter.completeWithError(e);
			}
			catch (RuntimeException ignored) {
				// 이미 끝난 연결이면 끝내기도 실패할 수 있다.
			}
		}
	}

	private void remove(Long groupId, SseEmitter emitter) {
		connections.computeIfPresent(groupId, (id, emitters) -> {
			emitters.remove(emitter);
			return emitters.isEmpty() ? null : emitters;
		});
	}

	/*
	 * 서버를 끌 때: 웹 서버의 정상 종료는 진행 중인 요청이 끝나기를 최대 30초 기다리는데, SSE 요청은 스스로 끝나지 않는다.
	 * 그래서 웹 서버보다 먼저(SmartLifecycle 기본 단계 = 가장 먼저 멈춤) 모든 연결을 끝낸다. 브라우저는 서버가 다시 뜨면 다시 연결한다.
	 */

	@Override
	public void start() {
		running = true;
	}

	@Override
	public void stop() {
		running = false;
		completeAll();
	}

	@Override
	public boolean isRunning() {
		return running;
	}

	@PreDestroy
	void shutdown() {
		running = false;
		sender.shutdownNow();
		completeAll();
	}

	private void completeAll() {
		connections.values().forEach(emitters -> List.copyOf(emitters).forEach(emitter -> {
			try {
				emitter.complete();
			}
			catch (RuntimeException ignored) {
				// 이미 끝난 연결이다.
			}
		}));
		connections.clear();
	}

}
