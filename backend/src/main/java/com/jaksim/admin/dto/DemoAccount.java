package com.jaksim.admin.dto;

import com.jaksim.group.MemberRole;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "시연 계정 하나")
public record DemoAccount(
		@Schema(description = "아이디", example = "demo") String loginId,
		@Schema(description = "표시 이름", example = "시연자") String displayName,
		@Schema(description = "시연 그룹에서의 역할") MemberRole role) {
}
