package com.jaksim.certification;

import static org.assertj.core.api.Assertions.assertThat;

import java.io.ByteArrayOutputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.SpringBootTest.WebEnvironment;
import org.springframework.boot.test.web.server.LocalServerPort;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.ApiSteps;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * MockMvc는 application.yml의 multipart 크기 제한을 적용하지 않으므로, 실제 서버(Tomcat)를 띄워 확인한다.
 * 10MB 사진은 multipart 경계·헤더가 더해져도 받아야 하고, 10MB를 넘으면 413 FILE_TOO_LARGE여야 한다(FR-013).
 */
@SpringBootTest(webEnvironment = WebEnvironment.RANDOM_PORT)
@Import(TestClockConfig.class)
class UploadSizeLimitServerTest {

	static final int TEN_MB = 10 * 1024 * 1024;
	static final String BOUNDARY = "----jaksimTestBoundary7MA4YWxkTrZu0gW";
	static final Path PHOTO_DIR = tempDir();

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@LocalServerPort
	int port;

	@Autowired
	MutableClock clock;

	@Autowired
	UserRepository userRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	CertificationRepository certificationRepository;

	final HttpClient http = HttpClient.newHttpClient();

	String cookie;
	long groupId;

	@BeforeEach
	void setUp() throws Exception {
		clock.setToday(TestClockConfig.TODAY);
		HttpResponse<String> signup = http.send(json("/api/auth/signup", """
				{"loginId":"size01","password":"%s","displayName":"크기"}
				""".formatted(ApiSteps.PASSWORD)), HttpResponse.BodyHandlers.ofString());
		assertThat(signup.statusCode()).isEqualTo(201);
		cookie = signup.headers().firstValue("Set-Cookie").orElseThrow().split(";", 2)[0];

		HttpResponse<String> group = http.send(json("/api/groups",
				ApiSteps.groupJson("매일 운동", "2026-11-26", "2026-12-09", 1000, null)),
				HttpResponse.BodyHandlers.ofString());
		assertThat(group.statusCode()).isEqualTo(201);
		groupId = ((Number) JsonPath.read(group.body(), "$.id")).longValue();
	}

	@AfterEach
	void cleanUp() throws IOException {
		certificationRepository.deleteAllInBatch();
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			for (Path file : files.toList()) {
				Files.delete(file);
			}
		}
	}

	private static Path tempDir() {
		try {
			return Files.createTempDirectory("jaksim-photos-");
		}
		catch (IOException e) {
			throw new UncheckedIOException(e);
		}
	}

	private HttpRequest json(String path, String body) {
		HttpRequest.Builder builder = HttpRequest.newBuilder(URI.create("http://localhost:" + port + path))
			.header("Content-Type", "application/json")
			.POST(HttpRequest.BodyPublishers.ofString(body));
		if (cookie != null) {
			builder.header("Cookie", cookie);
		}
		return builder.build();
	}

	private HttpResponse<String> uploadOfSize(int size) throws Exception {
		byte[] photo = Arrays.copyOf(ApiSteps.jpegBytes(), size);
		ByteArrayOutputStream body = new ByteArrayOutputStream(size + 512);
		body.write(("--" + BOUNDARY + "\r\n"
				+ "Content-Disposition: form-data; name=\"photo\"; filename=\"photo.jpg\"\r\n"
				+ "Content-Type: image/jpeg\r\n\r\n").getBytes(StandardCharsets.UTF_8));
		body.write(photo);
		body.write(("\r\n--" + BOUNDARY + "--\r\n").getBytes(StandardCharsets.UTF_8));

		HttpRequest request = HttpRequest
			.newBuilder(URI.create("http://localhost:" + port + "/api/groups/" + groupId + "/certifications"))
			.header("Content-Type", "multipart/form-data; boundary=" + BOUNDARY)
			.header("Cookie", cookie)
			.POST(HttpRequest.BodyPublishers.ofByteArray(body.toByteArray()))
			.build();
		return http.send(request, HttpResponse.BodyHandlers.ofString());
	}

	@Test
	void 정확히_10MB인_사진은_실제_서버에서_받는다() throws Exception {
		HttpResponse<String> response = uploadOfSize(TEN_MB);

		assertThat(response.statusCode()).isEqualTo(201);
	}

	@Test
	void 크기가_10MB를_넘는_사진은_실제_서버에서_413_FILE_TOO_LARGE다() throws Exception {
		HttpResponse<String> response = uploadOfSize(TEN_MB + 1);

		assertThat(response.statusCode()).isEqualTo(413);
		assertThat((String) JsonPath.read(response.body(), "$.code")).isEqualTo("FILE_TOO_LARGE");
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			assertThat(files.count()).isZero();
		}
	}

}
