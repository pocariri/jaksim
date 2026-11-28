package com.jaksim.board.dto;

import java.time.LocalDate;

import com.jaksim.board.DayStatus;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: days[] = { date, status, certificationId?, canReject }. */
@Schema(description = "현황판 표의 칸 하나(구성원 × 날짜)")
public record BoardDay(
		@Schema(description = "날짜", example = "2026-11-26") LocalDate date,
		@Schema(description = "CERTIFIED(인증) / MISSED(미인증) / REJECTED(반려) / EXEMPT(면제) / "
				+ "NOT_APPLICABLE(대상 아님) / FUTURE(아직 오지 않은 날)") DayStatus status,
		@Schema(description = "CERTIFIED 칸에는 인정된 인증 id. 방장에게는 REJECTED 칸에도 반려된 인증 id(그날 마지막으로 올린 것)를 담는다. "
				+ "그 밖에는 null. 사진은 /api/certifications/{certificationId}/photo", example = "12", nullable = true)
		Long certificationId,
		@Schema(description = "지금 보는 사람이 이 칸의 인증을 반려할 수 있으면 true(Certification.canReject와 같은 규칙: "
				+ "방장이 보는 남의 인정된 인증이고, 오늘이 그룹 시작일 ~ 종료 다음 날 안). 사진 창은 true일 때만 반려 버튼을 보여 준다",
				example = "false") boolean canReject) {
}
