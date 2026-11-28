package com.jaksim.board.dto;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: ranking[] = { rank, membershipId, displayName, certifiedDays, totalFine }. */
@Schema(description = "순위의 한 줄")
public record RankingEntry(
		@Schema(description = "순위(1부터)", example = "1") int rank,
		@Schema(description = "구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "표시 이름", example = "밥") String displayName,
		@Schema(description = "인정된 인증이 있는 날 수. 반려된 인증과 면제된 날은 세지 않는다", example = "10") int certifiedDays,
		@Schema(description = "누적 벌금(원, 상한 적용 뒤)", example = "2000") int totalFine) {
}
