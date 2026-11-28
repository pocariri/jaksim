package com.jaksim.board.dto;

import java.time.LocalDate;
import java.util.List;

import com.jaksim.group.dto.GroupDetail;

import io.swagger.v3.oas.annotations.media.Schema;

/**
 * contracts/api.md: Board = { group, today, dates, rows, ranking, fines, fund, ledger }.
 */
@Schema(description = "PC 현황판")
public record Board(
		@Schema(description = "그룹 상세") GroupDetail group,
		@Schema(description = "오늘(한국 시간)", example = "2026-11-26") LocalDate today,
		@Schema(description = "표의 날짜들. 시작일 ~ 종료일", example = "[\"2026-11-23\", \"2026-11-24\"]") List<LocalDate> dates,
		@Schema(description = "구성원별 줄(참여한 순)") List<BoardRow> rows,
		@Schema(description = "순위. 인증한 날 수가 많은 순 → 누적 벌금이 적은 순 → 먼저 참여한 순") List<RankingEntry> ranking,
		@Schema(description = "사람별 누적 벌금(참여한 순)") List<FineSummary> fines,
		@Schema(description = "공동 기금(원). 사람별 totalFine의 합", example = "12000") int fund,
		@Schema(description = "정산 내역(벌금 기록). 최신 날짜부터. 취소된 기록도 남는다") List<LedgerEntry> ledger) {
}
