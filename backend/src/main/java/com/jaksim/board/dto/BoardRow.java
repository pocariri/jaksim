package com.jaksim.board.dto;

import java.util.List;

import com.jaksim.group.MemberRole;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: rows[] = { membershipId, displayName, role, days }. */
@Schema(description = "현황판 표의 한 사람 줄")
public record BoardRow(
		@Schema(description = "구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "표시 이름", example = "밥") String displayName,
		@Schema(description = "역할") MemberRole role,
		@Schema(description = "날짜별 칸. Board.dates와 같은 순서") List<BoardDay> days) {
}
