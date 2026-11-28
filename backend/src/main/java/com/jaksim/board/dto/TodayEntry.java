package com.jaksim.board.dto;

import com.jaksim.board.DayStatus;
import com.jaksim.certification.dto.CertificationResponse;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: TodayEntry = { membershipId, displayName, status, certification? }. */
@Schema(description = "구성원 한 사람의 오늘 상태")
public record TodayEntry(
		@Schema(description = "구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "표시 이름", example = "밥") String displayName,
		@Schema(description = "오늘 칸의 상태. CERTIFIED / MISSED / REJECTED / EXEMPT / NOT_APPLICABLE / FUTURE. "
				+ "그룹 기간(시작일~종료일) 밖이면 NOT_APPLICABLE") DayStatus status,
		@Schema(description = "오늘 인정된(APPROVED) 인증. 없으면 null. 반려된 인증은 담지 않는다", nullable = true)
		CertificationResponse certification) {
}
