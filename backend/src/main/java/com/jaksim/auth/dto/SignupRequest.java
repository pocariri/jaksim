package com.jaksim.auth.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;

@Schema(description = "가입 요청")
public record SignupRequest(
		@Schema(description = "아이디. 영문 소문자와 숫자 4~20자. 서비스 전체에서 겹치면 안 된다", example = "alice01")
		@NotBlank(message = "아이디를 입력해 주세요.")
		@Pattern(regexp = "^[a-z0-9]{4,20}$", message = "아이디는 영문 소문자와 숫자 4~20자로 입력해 주세요.")
		String loginId,

		@Schema(description = "비밀번호. 8~64자", example = "password123")
		@NotBlank(message = "비밀번호를 입력해 주세요.")
		@Size(min = 8, max = 64, message = "비밀번호는 8~64자로 입력해 주세요.")
		String password,

		@Schema(description = "화면에 보이는 이름. 1~12자", example = "앨리스")
		@NotBlank(message = "표시 이름을 입력해 주세요.")
		@Size(max = 12, message = "표시 이름은 12자 이하로 입력해 주세요.")
		String displayName) {
}
