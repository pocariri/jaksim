package com.jaksim.group.dto;

import java.time.LocalDate;
import java.util.List;

import com.jaksim.group.GroupPhase;
import com.jaksim.group.MemberRole;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: GroupDetail = GroupSummary + { dailyFine, fineCap, inviteCode, members }. */
@Schema(description = "그룹 상세")
public record GroupDetail(
		@Schema(description = "그룹 id", example = "1") Long id,
		@Schema(description = "목표", example = "매일 30분 운동하기") String goal,
		@Schema(description = "시작일", example = "2026-12-01") LocalDate startDate,
		@Schema(description = "종료일", example = "2026-12-14") LocalDate endDate,
		@Schema(description = "UPCOMING(시작 전) / ACTIVE(기간 중) / GRACE(종료 다음 날) / CLOSED") GroupPhase phase,
		@Schema(description = "내 역할") MemberRole myRole,
		@Schema(description = "구성원 수", example = "2") int memberCount,
		@Schema(description = "하루 벌금(원)", example = "1000") int dailyFine,
		@Schema(description = "한 사람의 벌금 상한(원). 없으면 null", example = "10000", nullable = true) Integer fineCap,
		@Schema(description = "초대 코드. 모든 구성원에게 보인다", example = "AB12CD34") String inviteCode,
		@Schema(description = "구성원 목록(참여한 순)") List<Member> members) {
}
