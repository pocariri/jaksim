package com.jaksim.group.dto;

import java.time.LocalDate;

import com.jaksim.group.GroupPhase;
import com.jaksim.group.MemberRole;

import io.swagger.v3.oas.annotations.media.Schema;

@Schema(description = "내 그룹 목록의 한 줄")
public record GroupSummary(
		@Schema(description = "그룹 id", example = "1") Long id,
		@Schema(description = "목표", example = "매일 30분 운동하기") String goal,
		@Schema(description = "시작일", example = "2026-12-01") LocalDate startDate,
		@Schema(description = "종료일", example = "2026-12-14") LocalDate endDate,
		@Schema(description = "UPCOMING(시작 전) / ACTIVE(기간 중) / GRACE(종료 다음 날) / CLOSED") GroupPhase phase,
		@Schema(description = "내 역할") MemberRole myRole,
		@Schema(description = "구성원 수", example = "2") int memberCount) {
}
