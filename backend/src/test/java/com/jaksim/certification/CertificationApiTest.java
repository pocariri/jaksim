package com.jaksim.certification;

import static com.jaksim.support.ApiSteps.createGroup;
import static com.jaksim.support.ApiSteps.id;
import static com.jaksim.support.ApiSteps.inviteCode;
import static com.jaksim.support.ApiSteps.join;
import static com.jaksim.support.ApiSteps.jpegBytes;
import static com.jaksim.support.ApiSteps.signup;
import static com.jaksim.support.ApiSteps.upload;
import static com.jaksim.support.ApiSteps.uploadJpeg;
import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.matchesPattern;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;

import com.jayway.jsonpath.JsonPath;
import com.jaksim.auth.UserRepository;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * 인증 올리기와 사진 내려 주기(contracts/api.md "폰 화면", FR-010, FR-012, FR-013).
 * 고정 시계 기준 오늘 = 2026-11-26. 그룹 기간 = 2026-11-26 ~ 2026-12-09. 앨리스가 방장, 밥이 구성원, 찰리는 남이다.
 */
@SpringBootTest
@AutoConfigureMockMvc
@Import(TestClockConfig.class)
class CertificationApiTest {

	static final LocalDate TODAY = TestClockConfig.TODAY;
	static final Path PHOTO_DIR = tempDir();

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@Autowired
	MockMvc mockMvc;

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

	MockHttpSession alice;
	MockHttpSession bob;
	MockHttpSession charlie;
	long groupId;
	long bobMembershipId;

	@BeforeEach
	void setUp() throws Exception {
		clock.setToday(TODAY);
		alice = signup(mockMvc, "alice01", "앨리스");
		bob = signup(mockMvc, "bob01", "밥");
		charlie = signup(mockMvc, "charlie01", "찰리");
		String group = createGroup(mockMvc, alice, "매일 운동", "2026-11-26", "2026-12-09", 1000, null);
		groupId = id(group);
		String joined = join(mockMvc, bob, inviteCode(group));
		bobMembershipId = ((Number) JsonPath.read(joined, "$.members[1].membershipId")).longValue();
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

	private static long photoFileCount() throws IOException {
		try (Stream<Path> files = Files.list(PHOTO_DIR)) {
			return files.count();
		}
	}

	private long uploadAndGetId(MockHttpSession session) throws Exception {
		String body = uploadJpeg(mockMvc, session, groupId).andExpect(status().isCreated())
			.andReturn()
			.getResponse()
			.getContentAsString();
		return id(body);
	}

	// ---- 올리기 ----

	// US2 시나리오 2: 올리면 바로 인정된다(FR-012).
	@Test
	void 사진을_올리면_201_APPROVED_Certification이고_파일이_저장된다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.id").isNumber())
			.andExpect(jsonPath("$.membershipId").value(bobMembershipId))
			.andExpect(jsonPath("$.date").value("2026-11-26"))
			.andExpect(jsonPath("$.status").value("APPROVED"))
			.andExpect(jsonPath("$.uploadedAt").value("2026-11-26T12:00:00+09:00"))
			.andExpect(jsonPath("$.photoUrl").value(matchesPattern("^/api/certifications/\\d+/photo$")))
			.andExpect(jsonPath("$.canReject").value(false));

		assertThat(photoFileCount()).isEqualTo(1);
		assertThat(certificationRepository.findAll()).singleElement()
			.satisfies(c -> assertThat(c.getContentType()).isEqualTo("image/jpeg"));
	}

	// US2 시나리오 3, FR-012: 인정된 인증이 있는 날에는 또 올릴 수 없다.
	@Test
	void 같은_날_두_번째로_올리면_409_ALREADY_CERTIFIED이고_두_번째_파일은_남지_않는다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId).andExpect(status().isCreated());

		uploadJpeg(mockMvc, bob, groupId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("ALREADY_CERTIFIED"))
			.andExpect(jsonPath("$.message").value(matchesPattern(".*[가-힣].*")));

		assertThat(photoFileCount()).isEqualTo(1);
		assertThat(certificationRepository.count()).isEqualTo(1);
	}

	@Test
	void 다른_사람의_인증은_내_인증에_영향을_주지_않는다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId).andExpect(status().isCreated());
		uploadJpeg(mockMvc, alice, groupId).andExpect(status().isCreated());
	}

	@Test
	void 다음_날에는_다시_올릴_수_있다() throws Exception {
		uploadJpeg(mockMvc, bob, groupId).andExpect(status().isCreated());
		clock.setToday(TODAY.plusDays(1));

		uploadJpeg(mockMvc, bob, groupId).andExpect(status().isCreated()).andExpect(jsonPath("$.date").value("2026-11-27"));
	}

	// US2 시나리오 6: 기간이 아니면 올릴 수 없다.
	@Test
	void 시작_전_그룹에_올리면_409_OUT_OF_PERIOD이고_파일이_남지_않는다() throws Exception {
		long upcoming = id(createGroup(mockMvc, alice, "다음 주 운동", "2026-11-28", "2026-12-05", 1000, null));

		uploadJpeg(mockMvc, alice, upcoming)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"));

		assertThat(photoFileCount()).isZero();
		assertThat(certificationRepository.count()).isZero();
	}

	@Test
	void 종료_다음_날에_올리면_409_OUT_OF_PERIOD이고_파일이_남지_않는다() throws Exception {
		clock.setToday(LocalDate.of(2026, 12, 10));

		uploadJpeg(mockMvc, bob, groupId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"));

		assertThat(photoFileCount()).isZero();
	}

	// 한국 시간 자정 경계: 날짜는 서버가 사진을 모두 받은 시각(한국 시간)으로 정한다.
	@Test
	void 종료일_23시59분59초에는_올릴_수_있고_다음_날_0시에는_409다() throws Exception {
		clock.set(LocalDateTime.of(2026, 12, 9, 23, 59, 59));
		uploadJpeg(mockMvc, bob, groupId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.date").value("2026-12-09"))
			.andExpect(jsonPath("$.uploadedAt").value("2026-12-09T23:59:59+09:00"));

		clock.set(LocalDateTime.of(2026, 12, 10, 0, 0, 0));
		uploadJpeg(mockMvc, alice, groupId)
			.andExpect(status().isConflict())
			.andExpect(jsonPath("$.code").value("OUT_OF_PERIOD"));
	}

	@Test
	void 자정_직전에_인증하고_한국_시간_0시가_되면_새_날짜로_다시_올릴_수_있다() throws Exception {
		clock.set(LocalDateTime.of(2026, 11, 26, 23, 59, 59));
		uploadJpeg(mockMvc, bob, groupId).andExpect(status().isCreated()).andExpect(jsonPath("$.date").value("2026-11-26"));

		// 한국 시간 11-27 00:00 은 UTC로는 아직 11-26 15:00 이다. 날짜는 한국 시간으로 정해야 한다.
		clock.set(LocalDateTime.of(2026, 11, 27, 0, 0, 0));
		uploadJpeg(mockMvc, bob, groupId)
			.andExpect(status().isCreated())
			.andExpect(jsonPath("$.date").value("2026-11-27"))
			.andExpect(jsonPath("$.uploadedAt").value("2026-11-27T00:00:00+09:00"));
	}

	// US2 시나리오 5, FR-013: 형식은 파일 앞부분 바이트로 판별한다.
	@Test
	void 확장자와_Content_Type을_속인_텍스트_파일은_400이고_파일이_남지_않는다() throws Exception {
		MockMultipartFile fake = new MockMultipartFile("photo", "photo.jpg", "image/jpeg",
				"사진이 아니라 글자예요".getBytes(StandardCharsets.UTF_8));

		upload(mockMvc, bob, groupId, fake)
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"))
			.andExpect(jsonPath("$.message").value(matchesPattern(".*JPEG.*")));

		assertThat(photoFileCount()).isZero();
		assertThat(certificationRepository.count()).isZero();
	}

	@Test
	void 브라우저가_보낸_Content_Type이_틀려도_내용이_PNG면_image_png로_저장한다() throws Exception {
		byte[] png = { (byte) 0x89, 'P', 'N', 'G', 0x0D, 0x0A, 0x1A, 0x0A, 0, 0, 0, 0x0D, 1, 2, 3 };
		upload(mockMvc, bob, groupId, new MockMultipartFile("photo", "a.txt", "text/plain", png))
			.andExpect(status().isCreated());

		assertThat(certificationRepository.findAll()).singleElement()
			.satisfies(c -> assertThat(c.getContentType()).isEqualTo("image/png"));
	}

	@Test
	void photo_칸이_없으면_400이다() throws Exception {
		mockMvc.perform(multipart("/api/groups/{groupId}/certifications", groupId).session(bob))
			.andExpect(status().isBadRequest())
			.andExpect(jsonPath("$.code").value("INVALID_INPUT"));
	}

	@Test
	void 크기가_10MB를_넘으면_413_FILE_TOO_LARGE이고_파일이_남지_않는다() throws Exception {
		byte[] big = Arrays.copyOf(jpegBytes(), 10 * 1024 * 1024 + 1);

		upload(mockMvc, bob, groupId, new MockMultipartFile("photo", "big.jpg", "image/jpeg", big))
			.andExpect(status().isPayloadTooLarge())
			.andExpect(jsonPath("$.code").value("FILE_TOO_LARGE"));

		assertThat(photoFileCount()).isZero();
		assertThat(certificationRepository.count()).isZero();
	}

	@Test
	void 구성원이_아니면_올릴_때_403이고_파일이_남지_않는다() throws Exception {
		uploadJpeg(mockMvc, charlie, groupId)
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));

		assertThat(photoFileCount()).isZero();
	}

	@Test
	void 없는_그룹에_올리면_404다() throws Exception {
		uploadJpeg(mockMvc, bob, 999_999).andExpect(status().isNotFound()).andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

	@Test
	void 로그인하지_않고_올리면_401이다() throws Exception {
		uploadJpeg(mockMvc, new MockHttpSession(), groupId)
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));

		assertThat(photoFileCount()).isZero();
	}

	// ---- 사진 내려 주기 ----

	// FR-010, US2 시나리오 4: 같은 그룹 구성원은 친구의 사진을 본다.
	@Test
	void 같은_그룹_구성원은_사진을_받는다() throws Exception {
		long certId = uploadAndGetId(bob);

		mockMvc.perform(get("/api/certifications/{certId}/photo", certId).session(alice))
			.andExpect(status().isOk())
			.andExpect(header().string("Content-Type", "image/jpeg"))
			.andExpect(content().bytes(jpegBytes()));
	}

	@Test
	void 응답의_photoUrl로_사진을_받는다() throws Exception {
		String body = uploadJpeg(mockMvc, bob, groupId).andReturn().getResponse().getContentAsString();
		String photoUrl = JsonPath.read(body, "$.photoUrl");

		mockMvc.perform(get(photoUrl).session(bob)).andExpect(status().isOk());
	}

	// FR-010: 사진 파일 주소로 직접 접근해도 구성원이 아니면 막는다.
	@Test
	void 구성원이_아니면_사진을_받을_때_403이다() throws Exception {
		long certId = uploadAndGetId(bob);

		mockMvc.perform(get("/api/certifications/{certId}/photo", certId).session(charlie))
			.andExpect(status().isForbidden())
			.andExpect(jsonPath("$.code").value("FORBIDDEN"));
	}

	@Test
	void 로그인하지_않고_사진을_받으면_401이다() throws Exception {
		long certId = uploadAndGetId(bob);

		mockMvc.perform(get("/api/certifications/{certId}/photo", certId))
			.andExpect(status().isUnauthorized())
			.andExpect(jsonPath("$.code").value("UNAUTHORIZED"));
	}

	@Test
	void 없는_인증의_사진은_404다() throws Exception {
		mockMvc.perform(get("/api/certifications/{certId}/photo", 999_999).session(bob))
			.andExpect(status().isNotFound())
			.andExpect(jsonPath("$.code").value("NOT_FOUND"));
	}

}
