package com.jaksim.board.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: fines[] = { membershipId, displayName, totalFine, rawFine, capReached }. */
@Schema(description = "한 사람의 누적 벌금")
public record FineSummary(
		@Schema(description = "구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "표시 이름", example = "밥") String displayName,
		@Schema(description = "누적 벌금(원). 상한을 적용한 뒤의 값", example = "5000") int totalFine,
		@Schema(description = "상한을 적용하기 전의 합(원). 취소된 벌금은 빠진다", example = "7000") int rawFine,
		@Schema(description = "상한이 있고 합이 상한 이상이면 true", example = "true") boolean capReached) {
}
