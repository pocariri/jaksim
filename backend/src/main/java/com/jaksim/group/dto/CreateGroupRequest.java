package com.jaksim.group.dto;

import java.time.LocalDate;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

@Schema(description = "그룹 만들기 요청. 만든 사람이 방장이 된다")
public record CreateGroupRequest(
		@Schema(description = "목표. 1~50자", example = "매일 30분 운동하기")
		@NotBlank(message = "목표를 입력해 주세요.")
		@Size(max = 50, message = "목표는 50자 이하로 입력해 주세요.")
		String goal,

		@Schema(description = "시작일(YYYY-MM-DD). 오늘이거나 그 뒤여야 한다. 예시 값이 오늘보다 앞이면 오늘 이후 날짜로 바꿔서 실행한다",
				example = "2026-12-01")
		@NotNull(message = "시작일을 입력해 주세요.")
		LocalDate startDate,

		@Schema(description = "종료일(YYYY-MM-DD). 시작일과 같거나 그 뒤여야 한다", example = "2026-12-14")
		@NotNull(message = "종료일을 입력해 주세요.")
		LocalDate endDate,

		@Schema(description = "하루 벌금(원). 1 이상의 정수", example = "1000")
		@NotNull(message = "하루 벌금을 입력해 주세요.")
		@Min(value = 1, message = "하루 벌금은 1원 이상이어야 해요.")
		Integer dailyFine,

		@Schema(description = "한 사람의 벌금 상한(원). 비워 두면(null) 상한 없음. 정한다면 하루 벌금 이상", example = "10000",
				nullable = true)
		Integer fineCap) {
}
