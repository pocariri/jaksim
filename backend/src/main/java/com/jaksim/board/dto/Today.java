package com.jaksim.board.dto;

import java.time.LocalDate;
import java.util.List;

import com.jaksim.group.GroupPhase;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * contracts/api.md: Today = { date, goal, phase, canUpload, myTotalFine, my, members, myRejections }.
 */
@Schema(description = "폰 화면의 오늘 정보")
public record Today(
		@Schema(description = "오늘(한국 시간)", example = "2026-11-26") LocalDate date,
		@Schema(description = "그룹 목표", example = "매일 30분 운동하기") String goal,
		@Schema(description = "UPCOMING(시작 전) / ACTIVE(기간 중) / GRACE(종료 다음 날) / CLOSED") GroupPhase phase,
		@Schema(description = "지금 사진을 올릴 수 있는가. 기간 중(ACTIVE)이고 오늘 인정된 인증이 없을 때만 true",
				example = "true") boolean canUpload,
		@Schema(description = "내 누적 벌금(원). 현황판의 내 벌금과 같은 값. 정산이 생기기 전에는 0", example = "0")
		int myTotalFine,
		@Schema(description = "나의 오늘 상태") TodayEntry my,
		@Schema(description = "나를 포함한 모든 구성원의 오늘 상태(참여한 순)") List<TodayEntry> members,
		@Schema(description = "내 인증 가운데 반려된 것. 반려된 시각이 최신인 순. 다른 사람의 반려는 담지 않는다. 없으면 빈 목록")
		List<Rejection> myRejections) {
}
