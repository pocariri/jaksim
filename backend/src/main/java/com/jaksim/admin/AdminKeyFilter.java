package com.jaksim.admin;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;

import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import org.springframework.web.util.UrlPathHelper;

import com.jaksim.common.ErrorCode;
import com.jaksim.common.ErrorResponse;

import tools.jackson.databind.json.JsonMapper;

/**
 * 운영자 기능(/api/admin)의 키 검사(contracts/api.md "운영자"). 요청 헤더 X-Admin-Key가 환경 변수 ADMIN_KEY와 같아야 한다.
 * 다르거나 없으면 403. ADMIN_KEY가 비어 있으면 모든 요청을 거부한다.
 * 로그인 검사(SecurityConfig)는 이 주소를 통과시키고, 이 필터가 대신 막는다.
 * 바깥에서는 Nginx가 이 주소를 404로 막는다. 이 필터는 서버 안에서 부를 때의 검사다.
 */
@Component
public class AdminKeyFilter extends OncePerRequestFilter {

	static final String HEADER = "X-Admin-Key";
	private static final String ADMIN_PATH = "/api/admin";

	/** 퍼센트 부호로 바꾼 주소(/api/%61dmin)도 풀어서 비교한다. */
	private static final UrlPathHelper PATH_HELPER = new UrlPathHelper();

	private final byte[] adminKey;
	private final JsonMapper jsonMapper;

	public AdminKeyFilter(@Value("${jaksim.admin-key:}") String adminKey, JsonMapper jsonMapper) {
		this.adminKey = adminKey.getBytes(StandardCharsets.UTF_8);
		this.jsonMapper = jsonMapper;
	}

	@Override
	protected boolean shouldNotFilter(HttpServletRequest request) {
		String path = PATH_HELPER.getPathWithinApplication(request);
		return !(path.equals(ADMIN_PATH) || path.startsWith(ADMIN_PATH + "/"));
	}

	@Override
	protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
			throws ServletException, IOException {
		if (keyMatches(request.getHeader(HEADER))) {
			chain.doFilter(request, response);
			return;
		}
		response.setStatus(ErrorCode.FORBIDDEN.getStatus().value());
		response.setContentType(MediaType.APPLICATION_JSON_VALUE);
		response.setCharacterEncoding(StandardCharsets.UTF_8.name());
		jsonMapper.writeValue(response.getOutputStream(),
				new ErrorResponse(ErrorCode.FORBIDDEN.name(), "운영자 키가 올바르지 않아요."));
	}

	private boolean keyMatches(String given) {
		if (adminKey.length == 0 || given == null) {
			return false;
		}
		// 걸리는 시간으로 키를 알아낼 수 없게 길이와 상관없이 같은 방식으로 비교한다.
		return MessageDigest.isEqual(adminKey, given.getBytes(StandardCharsets.UTF_8));
	}

}
