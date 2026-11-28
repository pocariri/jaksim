package com.jaksim.board.dto;

import java.time.LocalDate;

import com.jaksim.fine.FineReason;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: ledger[] = { fineId, date, membershipId, displayName, amount, reason, cancelled }. */
@Schema(description = "정산 내역의 한 줄(벌금 기록 하나)")
public record LedgerEntry(
		@Schema(description = "벌금 기록 id", example = "7") Long fineId,
		@Schema(description = "벌금이 붙은 날", example = "2026-11-25") LocalDate date,
		@Schema(description = "구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "표시 이름", example = "밥") String displayName,
		@Schema(description = "금액(원)", example = "1000") int amount,
		@Schema(description = "MISSED(미인증) / REJECTED(반려)") FineReason reason,
		@Schema(description = "면제로 취소된 기록이면 true. 화면에는 \"취소(면제)\"로 보여 준다", example = "false")
		boolean cancelled) {
}
