package com.jaksim.board.dto;

import java.time.LocalDate;

import com.jaksim.board.DayStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: days[] = { date, status, certificationId? }. */
@Schema(description = "현황판 표의 칸 하나(구성원 × 날짜)")
public record BoardDay(
		@Schema(description = "날짜", example = "2026-11-26") LocalDate date,
		@Schema(description = "CERTIFIED(인증) / MISSED(미인증) / REJECTED(반려) / EXEMPT(면제) / "
				+ "NOT_APPLICABLE(대상 아님) / FUTURE(아직 오지 않은 날)") DayStatus status,
		@Schema(description = "인정된 인증 id. CERTIFIED 칸에만 담고 나머지는 null. "
				+ "사진은 /api/certifications/{certificationId}/photo", example = "12", nullable = true)
		Long certificationId) {
}
