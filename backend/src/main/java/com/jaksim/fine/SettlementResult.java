package com.jaksim.fine;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: POST /api/admin/settle 의 응답 { settledThrough, groups, finesCreated, finesCancelled }. */
@Schema(description = "정산 결과")
public record SettlementResult(
		@Schema(description = "이 날짜까지 정산했다", example = "2026-11-25") LocalDate settledThrough,
		@Schema(description = "이번에 정산할 날짜가 있었던 그룹 수. 이미 정산된 그룹은 세지 않는다", example = "1") int groups,
		@Schema(description = "새로 만든 벌금 기록 수", example = "3") int finesCreated,
		@Schema(description = "취소한 벌금 기록 수", example = "0") int finesCancelled) {
}
