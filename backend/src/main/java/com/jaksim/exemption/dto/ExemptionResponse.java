package com.jaksim.exemption.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.LocalDateTime;

import com.jaksim.config.ClockConfig;
import com.jaksim.exemption.Exemption;
import com.jaksim.exemption.ExemptionStatus;
import com.jaksim.group.BetGroup;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: Exemption = { id, membershipId, displayName, date, reason, status, createdAt, decidedAt? }. */
@Schema(name = "Exemption", description = "면제 신청 한 건")
public record ExemptionResponse(
		@Schema(description = "면제 신청 id", example = "7") Long id,
		@Schema(description = "신청한 사람의 구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "신청한 사람의 이름", example = "밥") String displayName,
		@Schema(description = "면제받을 날(한국 시간)", example = "2026-11-27") LocalDate date,
		@Schema(description = "사유", example = "병원 진료") String reason,
		@Schema(description = "PENDING(대기) / APPROVED(승인) / REJECTED(거절). "
				+ "처리 기간(종료 다음 날 끝)이 지난 PENDING은 REJECTED로 내려 준다") ExemptionStatus status,
		@Schema(description = "신청한 시각(ISO 8601, 한국 시간)", example = "2026-11-26T09:00:00+09:00")
		OffsetDateTime createdAt,
		@Schema(description = "승인하거나 거절한 시각. 대기 중이거나 처리 기간이 지나 거절로 본 신청은 null. "
				+ "방장 본인의 신청은 createdAt과 같다", example = "2026-11-26T10:00:00+09:00", nullable = true)
		OffsetDateTime decidedAt) {

	public static ExemptionResponse of(Exemption exemption, BetGroup group, LocalDate today) {
		return new ExemptionResponse(exemption.getId(), exemption.getMembership().getId(),
				exemption.getMembership().getUser().getDisplayName(), exemption.getExemptDate(), exemption.getReason(),
				exemption.effectiveStatus(group, today), offset(exemption.getCreatedAt()),
				offset(exemption.getDecidedAt()));
	}

	private static OffsetDateTime offset(LocalDateTime time) {
		return time == null ? null : time.atZone(ClockConfig.ZONE).toOffsetDateTime();
	}

}
