package com.jaksim.group;

import static org.assertj.core.api.Assertions.assertThat;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.TimeUnit;

import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.transaction.support.TransactionTemplate;

import com.jaksim.auth.User;
import com.jaksim.auth.UserRepository;

/**
 * data-model.md "잠금 규칙": findByIdForUpdate는 그룹 행을 잠근다.
 * 한 트랜잭션이 잠근 동안 다른 트랜잭션의 같은 조회는 기다려야 한다.
 */
@SpringBootTest
class BetGroupLockTest {

	@Autowired
	BetGroupRepository betGroupRepository;

	@Autowired
	MembershipRepository membershipRepository;

	@Autowired
	UserRepository userRepository;

	@Autowired
	TransactionTemplate transactionTemplate;

	@AfterEach
	void cleanUp() {
		membershipRepository.deleteAllInBatch();
		betGroupRepository.deleteAllInBatch();
		userRepository.deleteAllInBatch();
	}

	@Test
	void 잠근_그룹_행을_다른_트랜잭션이_잠그려면_먼저_잠근_쪽이_끝날_때까지_기다린다() throws Exception {
		LocalDateTime now = LocalDateTime.of(2026, 11, 26, 12, 0);
		User owner = userRepository.save(new User("lock01", "$2a$hash", "방장", now));
		Long groupId = betGroupRepository.save(new BetGroup("매일 운동", LocalDate.of(2026, 11, 26),
				LocalDate.of(2026, 12, 9), 1000, null, "LOCK1234", owner, now)).getId();

		CountDownLatch firstLocked = new CountDownLatch(1);
		CountDownLatch releaseFirst = new CountDownLatch(1);

		CompletableFuture<Void> first = CompletableFuture.runAsync(() -> transactionTemplate.executeWithoutResult(s -> {
			betGroupRepository.findByIdForUpdate(groupId).orElseThrow();
			firstLocked.countDown();
			await(releaseFirst);
		}));
		assertThat(firstLocked.await(5, TimeUnit.SECONDS)).isTrue();

		CompletableFuture<Void> second = CompletableFuture.runAsync(() -> transactionTemplate
			.executeWithoutResult(s -> betGroupRepository.findByIdForUpdate(groupId).orElseThrow()));

		Thread.sleep(300);
		assertThat(second).as("먼저 잠근 트랜잭션이 끝나기 전에는 두 번째 잠금이 끝나면 안 된다").isNotDone();

		releaseFirst.countDown();
		first.get(5, TimeUnit.SECONDS);
		second.get(5, TimeUnit.SECONDS);
	}

	private static void await(CountDownLatch latch) {
		try {
			latch.await(5, TimeUnit.SECONDS);
		}
		catch (InterruptedException e) {
			Thread.currentThread().interrupt();
		}
	}

}
