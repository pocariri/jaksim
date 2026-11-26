package com.jaksim.auth;

import java.time.Clock;
import java.time.LocalDateTime;

import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import com.jaksim.auth.dto.LoginRequest;
import com.jaksim.auth.dto.SignupRequest;
import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorCode;

@Service
public class AuthService {

	private final UserRepository userRepository;
	private final PasswordEncoder passwordEncoder;
	private final Clock clock;

	public AuthService(UserRepository userRepository, PasswordEncoder passwordEncoder, Clock clock) {
		this.userRepository = userRepository;
		this.passwordEncoder = passwordEncoder;
		this.clock = clock;
	}

	@Transactional
	public User signup(SignupRequest request) {
		if (userRepository.findByLoginId(request.loginId()).isPresent()) {
			throw new ApiException(ErrorCode.LOGIN_ID_TAKEN);
		}
		User user = new User(request.loginId(), passwordEncoder.encode(request.password()), request.displayName(),
				LocalDateTime.now(clock));
		try {
			return userRepository.saveAndFlush(user);
		}
		catch (DataIntegrityViolationException e) {
			// 같은 아이디로 거의 동시에 가입한 경우. DB의 유일 제약이 막는다.
			throw new ApiException(ErrorCode.LOGIN_ID_TAKEN);
		}
	}

	@Transactional(readOnly = true)
	public User login(LoginRequest request) {
		return userRepository.findByLoginId(request.loginId())
			.filter(user -> passwordEncoder.matches(request.password(), user.getPasswordHash()))
			.orElseThrow(() -> new ApiException(ErrorCode.BAD_CREDENTIALS));
	}

	@Transactional(readOnly = true)
	public User get(Long userId) {
		return userRepository.findById(userId).orElseThrow(() -> new ApiException(ErrorCode.UNAUTHORIZED));
	}

}
