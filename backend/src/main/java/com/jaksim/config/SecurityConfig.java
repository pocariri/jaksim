package com.jaksim.config;

import java.nio.charset.StandardCharsets;

import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.MediaType;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configurers.AbstractHttpConfigurer;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.context.HttpSessionSecurityContextRepository;
import org.springframework.security.web.context.SecurityContextRepository;

import com.jaksim.common.ErrorCode;
import com.jaksim.common.ErrorResponse;

import tools.jackson.databind.json.JsonMapper;

/**
 * 세션 쿠키 방식 로그인(research.md 4번).
 * 쿠키의 HttpOnly·SameSite=Lax는 application.yml의 server.servlet.session.cookie에서 정한다.
 * CSRF 토큰은 쓰지 않고 SameSite=Lax 쿠키에 기댄다.
 */
@Configuration
public class SecurityConfig {

	@Bean
	public SecurityFilterChain securityFilterChain(HttpSecurity http, JsonMapper jsonMapper,
			SecurityContextRepository securityContextRepository) throws Exception {
		http
			.csrf(AbstractHttpConfigurer::disable)
			// 로그인·로그아웃은 AuthController가 직접 한다. 기본 POST /logout(리다이렉트)은 끈다.
			.logout(AbstractHttpConfigurer::disable)
			.securityContext(c -> c.securityContextRepository(securityContextRepository))
			.authorizeHttpRequests(auth -> auth
				.requestMatchers("/api/auth/signup", "/api/auth/login").permitAll()
				.requestMatchers("/api/swagger-ui/**", "/api/v3/api-docs/**").permitAll()
				// 운영자 기능은 로그인 대신 X-Admin-Key로 따로 검사한다(T033).
				.requestMatchers("/api/admin/**").permitAll()
				.anyRequest().authenticated())
			.exceptionHandling(e -> e.authenticationEntryPoint(unauthorizedJson(jsonMapper)));
		return http.build();
	}

	/** 로그인 상태를 세션에 저장하고 읽는다. AuthController가 로그인할 때 여기에 저장한다. */
	@Bean
	public SecurityContextRepository securityContextRepository() {
		return new HttpSessionSecurityContextRepository();
	}

	@Bean
	public PasswordEncoder passwordEncoder() {
		return new BCryptPasswordEncoder();
	}

	/** 로그인하지 않은 요청에는 로그인 화면으로 보내지 않고 401과 {code, message}를 준다. */
	private static AuthenticationEntryPoint unauthorizedJson(JsonMapper jsonMapper) {
		return (request, response, authException) -> {
			response.setStatus(ErrorCode.UNAUTHORIZED.getStatus().value());
			response.setContentType(MediaType.APPLICATION_JSON_VALUE);
			response.setCharacterEncoding(StandardCharsets.UTF_8.name());
			jsonMapper.writeValue(response.getOutputStream(), ErrorResponse.of(ErrorCode.UNAUTHORIZED));
		};
	}

}
