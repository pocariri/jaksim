package com.jaksim.board.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: Rejection = { certificationId, date, rejectedAt }. */
@Schema(description = "내 인증 가운데 반려된 것. 반려된 날이 오늘이면 자정 전까지 다시 올릴 수 있다")
public record Rejection(
		@Schema(description = "반려된 인증 id", example = "12") Long certificationId,
		@Schema(description = "인증한 날", example = "2026-11-26") LocalDate date,
		@Schema(description = "반려된 시각(ISO 8601, 한국 시간)", example = "2026-11-26T21:10:00+09:00")
		OffsetDateTime rejectedAt) {
}
