package com.jaksim.exemption.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "면제 신청 요청")
public record CreateExemptionRequest(
		@Schema(description = "면제받을 날(YYYY-MM-DD). 오늘이거나 그 뒤이고 그룹 종료일 이하. "
				+ "예시 값이 오늘보다 앞이면 오늘 이후의 그룹 기간 날짜로 바꿔서 실행한다", example = "2026-11-27")
		@NotNull(message = "날짜를 입력해 주세요.")
		LocalDate date,

		@Schema(description = "사유. 1~100자(앞뒤 공백은 빼고 저장한다)", example = "병원 진료")
		@NotBlank(message = "사유를 입력해 주세요.")
		@Size(max = 100, message = "사유는 100자 이하로 입력해 주세요.")
		String reason) {
}
