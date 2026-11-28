package com.jaksim.realtime;

import java.io.IOException;
import java.io.InputStream;
import java.io.UncheckedIOException;
import java.net.CookieManager;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;

/**
 * 실제 서버(무작위 포트)에 붙는 테스트용 HTTP 클라이언트. 사람 한 명 = 쿠키 저장소 하나.
 * {@link #openEvents(long)}는 SSE 연결을 열고, 받은 글자를 뒤에서 계속 모은다.
 */
final class SseClient {

	private final String baseUrl;
	private final HttpClient http;

	SseClient(int port) {
		this.baseUrl = "http://localhost:" + port;
		this.http = HttpClient.newBuilder().cookieHandler(new CookieManager()).connectTimeout(Duration.ofSeconds(5)).build();
	}

	HttpResponse<String> postJson(String path, String json) {
		return send(HttpRequest.newBuilder(URI.create(baseUrl + path))
			.header("Content-Type", "application/json")
			.timeout(Duration.ofSeconds(10))
			.POST(HttpRequest.BodyPublishers.ofString(json))
			.build());
	}

	HttpResponse<String> get(String path) {
		return send(HttpRequest.newBuilder(URI.create(baseUrl + path)).timeout(Duration.ofSeconds(10)).GET().build());
	}

	HttpResponse<String> signup(String loginId, String displayName) {
		return postJson("/api/auth/signup", """
				{"loginId":"%s","password":"password123","displayName":"%s"}
				""".formatted(loginId, displayName));
	}

	/** EventSource처럼 Accept: text/event-stream으로 연결한다. 머리글이 오면 바로 돌아온다. */
	Stream openEvents(long groupId) {
		HttpRequest request = HttpRequest.newBuilder(URI.create(baseUrl + "/api/groups/" + groupId + "/events"))
			.header("Accept", "text/event-stream")
			.GET()
			.build();
		try {
			HttpResponse<InputStream> response = http.send(request, HttpResponse.BodyHandlers.ofInputStream());
			return new Stream(response);
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	private HttpResponse<String> send(HttpRequest request) {
		try {
			return http.send(request, HttpResponse.BodyHandlers.ofString());
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
			throw new IllegalStateException(e);
		}
	}

	/** 열린 SSE 연결. 받은 글자는 text()로, 서버가 연결을 끝냈는지는 ended()로 본다. */
	static final class Stream implements AutoCloseable {

		final HttpResponse<InputStream> response;
		private final StringBuffer received = new StringBuffer();
		private volatile boolean ended;
		private final Thread reader;

		Stream(HttpResponse<InputStream> response) {
			this.response = response;
			this.reader = Thread.ofVirtual().start(() -> {
				byte[] buffer = new byte[1024];
				try (InputStream in = response.body()) {
					int n;
					while ((n = in.read(buffer)) != -1) {
						received.append(new String(buffer, 0, n, StandardCharsets.UTF_8));
					}
				}
				catch (IOException e) {
					// 테스트가 닫았거나 서버가 끊었다.
				}
				ended = true;
			});
		}

		String text() {
			return received.toString();
		}

		boolean ended() {
			return ended;
		}

		/** 클라이언트 쪽에서 연결을 닫는다(브라우저 창을 닫은 것과 같다). */
		@Override
		public void close() {
			try {
				response.body().close();
			}
			catch (IOException e) {
				// 이미 닫혔다.
			}
			reader.interrupt();
		}

	}

}
