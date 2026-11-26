package com.jaksim.group.dto;

import java.time.LocalDate;

import com.jaksim.group.MemberRole;
import com.jaksim.group.Membership;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "그룹 구성원")
public record Member(
		@Schema(description = "구성원 자격 id", example = "1") Long membershipId,
		@Schema(description = "표시 이름", example = "앨리스") String displayName,
		@Schema(description = "역할") MemberRole role,
		@Schema(description = "참여한 날(한국 시간)", example = "2026-12-01") LocalDate joinedDate) {

	public static Member from(Membership membership) {
		return new Member(membership.getId(), membership.getUser().getDisplayName(), membership.getRole(),
				membership.getJoinedDate());
	}

}
