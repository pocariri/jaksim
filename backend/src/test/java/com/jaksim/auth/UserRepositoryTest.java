package com.jaksim.auth;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.time.LocalDateTime;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.data.jpa.test.autoconfigure.DataJpaTest;
import org.springframework.dao.DataIntegrityViolationException;

@DataJpaTest
class UserRepositoryTest {

	@Autowired
	UserRepository userRepository;

	private static final LocalDateTime NOW = LocalDateTime.of(2026, 11, 26, 9, 0);

	@Test
	void 저장한_사용자를_login_id로_찾는다() {
		userRepository.saveAndFlush(new User("alice01", "$2a$10$hash", "앨리스", NOW));

		User found = userRepository.findByLoginId("alice01").orElseThrow();

		assertThat(found.getId()).isNotNull();
		assertThat(found.getLoginId()).isEqualTo("alice01");
		assertThat(found.getPasswordHash()).isEqualTo("$2a$10$hash");
		assertThat(found.getDisplayName()).isEqualTo("앨리스");
		assertThat(found.getCreatedAt()).isEqualTo(NOW);
	}

	@Test
	void 없는_login_id는_비어_있다() {
		assertThat(userRepository.findByLoginId("nobody")).isEmpty();
	}

	@Test
	void 같은_login_id를_두_번_저장하면_거부된다() {
		userRepository.saveAndFlush(new User("alice01", "$2a$10$hash", "앨리스", NOW));

		assertThatThrownBy(() -> userRepository.saveAndFlush(new User("alice01", "$2a$10$other", "다른 앨리스", NOW)))
			.isInstanceOf(DataIntegrityViolationException.class);
	}

}
