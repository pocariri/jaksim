package com.jaksim.auth;

import java.util.List;

import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.core.context.SecurityContext;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.authentication.logout.SecurityContextLogoutHandler;
import org.springframework.security.web.context.SecurityContextRepository;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.jaksim.auth.dto.LoginRequest;
import com.jaksim.auth.dto.Me;
import com.jaksim.auth.dto.SignupRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 계정 API (contracts/api.md "계정").
 * 로그인 상태는 세션에 저장한 SecurityContext로 유지한다. 인증 주체(principal)는 사용자 id(Long)다.
 */
@Tag(name = "계정", description = "가입, 로그인, 로그아웃, 내 정보")
@RestController
@RequestMapping("/api/auth")
public class AuthController {

	private final AuthService authService;
	private final SecurityContextRepository securityContextRepository;
	private final SecurityContextLogoutHandler logoutHandler = new SecurityContextLogoutHandler();

	public AuthController(AuthService authService, SecurityContextRepository securityContextRepository) {
		this.authService = authService;
		this.securityContextRepository = securityContextRepository;
	}

	@Operation(summary = "가입", description = "가입하면 바로 로그인된 상태가 된다. 아이디가 이미 쓰이고 있으면 409 LOGIN_ID_TAKEN")
	@PostMapping("/signup")
	@ResponseStatus(HttpStatus.CREATED)
	public Me signup(@Valid @RequestBody SignupRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		User user = authService.signup(body);
		startSession(user, request, response);
		return Me.from(user);
	}

	@Operation(summary = "로그인", description = "아이디나 비밀번호가 틀리면 401 BAD_CREDENTIALS")
	@PostMapping("/login")
	public Me login(@Valid @RequestBody LoginRequest body, HttpServletRequest request,
			HttpServletResponse response) {
		User user = authService.login(body);
		startSession(user, request, response);
		return Me.from(user);
	}

	@Operation(summary = "로그아웃", description = "세션을 끝낸다")
	@PostMapping("/logout")
	@ResponseStatus(HttpStatus.NO_CONTENT)
	public void logout(HttpServletRequest request, HttpServletResponse response, Authentication authentication) {
		logoutHandler.logout(request, response, authentication);
	}

	@Operation(summary = "내 정보", description = "로그인하지 않았으면 401")
	@GetMapping("/me")
	public Me me(@AuthenticationPrincipal Long userId) {
		return Me.from(authService.get(userId));
	}

	private void startSession(User user, HttpServletRequest request, HttpServletResponse response) {
		// 세션 고정 공격 방지: 로그인 전에 있던 세션은 id를 바꾼다.
		if (request.getSession(false) != null) {
			request.changeSessionId();
		}
		SecurityContext context = SecurityContextHolder.createEmptyContext();
		context.setAuthentication(UsernamePasswordAuthenticationToken.authenticated(user.getId(), null, List.of()));
		SecurityContextHolder.setContext(context);
		securityContextRepository.saveContext(context, request, response);
	}

}
