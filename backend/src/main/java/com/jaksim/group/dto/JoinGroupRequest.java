package com.jaksim.group.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;

@Schema(description = "초대 코드로 참여 요청")
public record JoinGroupRequest(
		@Schema(description = "초대 코드(영문 대문자와 숫자 8자리). 서버가 앞뒤 공백을 없애고 대문자로 바꿔서 찾는다. "
				+ "예시 값 대신 그룹을 만들 때 받은 inviteCode를 넣는다",
				example = "AB12CD34")
		@NotBlank(message = "초대 코드를 입력해 주세요.")
		String inviteCode) {
}
