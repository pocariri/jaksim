package com.jaksim.admin.dto;

import java.util.List;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: { groupId, inviteCode, accounts: [{loginId, displayName, role}] }. 비밀번호는 담지 않는다. */
@Schema(description = "만든 시연 데이터")
public record DemoSeedResult(
		@Schema(description = "시연 그룹 id", example = "1") Long groupId,
		@Schema(description = "시연 그룹의 초대 코드", example = "AB12CD34") String inviteCode,
		@Schema(description = "시연 계정들(참여한 순). 비밀번호는 환경 변수 DEMO_PASSWORD") List<DemoAccount> accounts) {
}
