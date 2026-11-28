package com.jaksim.certification;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.catchThrowable;

import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.TimeUnit;
import java.util.stream.Stream;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.transaction.support.TransactionTemplate;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;
import com.jaksim.certification.dto.CertificationResponse;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;
import com.jaksim.group.BetGroup;
import com.jaksim.group.BetGroupRepository;
import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;
import com.jaksim.group.MembershipRepository;
import com.jaksim.support.ApiSteps;
import com.jaksim.support.MutableClock;
import com.jaksim.support.TestClockConfig;

/**
 * data-model.md "잠금 규칙": 인증 올리기는 그룹 행을 잠근 뒤에 시계를 읽고 중복을 검사한다.
 * 다른 트랜잭션이 그룹 행을 잡고 있는 동안 올리기를 시작해, 잠금이 풀린 뒤의 상태로 판단하는지 본다.
 */
@SpringBootTest
@Import(TestClockConfig.class)
class CertificationLockTest {

	static final Path PHOTO_DIR = tempDir();
	static final LocalDate END = LocalDate.of(2026, 12, 9);

	@DynamicPropertySource
	static void photoDir(DynamicPropertyRegistry registry) {
		registry.add("jaksim.photo-dir", PHOTO_DIR::toString);
	}

	@Autowired
	CertificationService certificationService;

	@Autowired
	CertificationRepository certificationRepository;

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	TransactionTemplate transactionTemplate;

	@Autowired
	MutableClock clock;

	Long userId;
	Long groupId;
	Membership membership;

	@BeforeEach
	void setUp() {
		LocalDateTime now = TestClockConfig.TODAY.atTime(12, 0);
		clock.set(now);
		User user = userRepository.save(new User("lock01", "$2a$hash", "잠금", now));
		BetGroup group = betGroupRepository.save(new BetGroup("매일 운동", TestClockConfig.TODAY, END, 1000, null,
				"LOCK1234", user, now));
		membership = membershipRepository.save(new Membership(group, user, MemberRole.OWNER, now, TestClockConfig.TODAY));
		userId = user.getId();
		groupId = group.getId();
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

	private CompletableFuture<CertificationResponse> uploadInBackground() {
		MockMultipartFile photo = new MockMultipartFile("photo", "p.jpg", "image/jpeg", ApiSteps.jpegBytes());
		return CompletableFuture.supplyAsync(() -> certificationService.upload(userId, groupId, photo));
	}

	/** 그룹 행을 잡은 채 work를 실행한다. 그동안 시작한 올리기는 끝나면 안 된다. */
	private CompletableFuture<CertificationResponse> uploadWhileGroupLocked(Runnable work) {
		CompletableFuture<CertificationResponse>[] upload = new CompletableFuture[1];
		transactionTemplate.executeWithoutResult(s -> {
			betGroupRepository.findByIdForUpdate(groupId).orElseThrow();
			upload[0] = uploadInBackground();
			sleep(500);
			assertThat(upload[0]).as("그룹 행이 잠긴 동안 올리기는 기다려야 한다").isNotDone();
			work.run();
		});
		return upload[0];
	}

	private static ApiException apiFailure(CompletableFuture<?> future) {
		Throwable thrown = catchThrowable(() -> future.get(5, TimeUnit.SECONDS));
		assertThat(thrown).isInstanceOf(ExecutionException.class);
		assertThat(thrown.getCause()).isInstanceOf(ApiException.class);
		return (ApiException) thrown.getCause();
	}

	private static void sleep(long millis) {
		try {
			Thread.sleep(millis);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

	@Test
	void 잠금을_기다리는_동안_같은_날_인증이_먼저_저장되면_409이고_파일이_남지_않는다() throws Exception {
		CompletableFuture<CertificationResponse> upload = uploadWhileGroupLocked(() -> certificationRepository
			.save(new Certification(membership, TestClockConfig.TODAY, "first.jpg", "image/jpeg", LocalDateTime.now(clock))));

		assertThat(apiFailure(upload).getErrorCode()).isEqualTo(ErrorCode.ALREADY_CERTIFIED);
		assertThat(photoFileCount()).isZero();
		assertThat(certificationRepository.count()).isEqualTo(1);
	}

	@Test
	void 종료일_자정_직전에_올리기를_시작해도_잠금이_풀린_뒤가_다음_날이면_409다() throws Exception {
		clock.set(END.atTime(23, 59, 59));

		CompletableFuture<CertificationResponse> upload = uploadWhileGroupLocked(
				() -> clock.set(END.plusDays(1).atStartOfDay()));

		assertThat(apiFailure(upload).getErrorCode()).isEqualTo(ErrorCode.OUT_OF_PERIOD);
		assertThat(photoFileCount()).isZero();
	}

	@Test
	void 잠금이_풀린_뒤가_다음_날이면_다음_날짜로_저장된다() throws Exception {
		clock.set(LocalDateTime.of(2026, 11, 26, 23, 59, 59));

		CompletableFuture<CertificationResponse> upload = uploadWhileGroupLocked(
				() -> clock.set(LocalDateTime.of(2026, 11, 27, 0, 0, 0)));

		assertThat(upload.get(5, TimeUnit.SECONDS).date()).isEqualTo(LocalDate.of(2026, 11, 27));
		assertThat(photoFileCount()).isEqualTo(1);
	}

}
