package com.jaksim.auth.dto;

import com.jaksim.auth.User;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "로그인한 나")
public record Me(
		@Schema(description = "사용자 id", example = "1") Long id,
		@Schema(description = "아이디", example = "alice01") String loginId,
		@Schema(description = "표시 이름", example = "앨리스") String displayName) {

	public static Me from(User user) {
		return new Me(user.getId(), user.getLoginId(), user.getDisplayName());
	}

}
