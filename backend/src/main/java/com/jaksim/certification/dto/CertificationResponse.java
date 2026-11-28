package com.jaksim.certification.dto;

import java.time.LocalDate;
import java.time.OffsetDateTime;

import com.jaksim.certification.Certification;
import com.jaksim.certification.CertificationStatus;
import com.jaksim.config.ClockConfig;

import io.swagger.v3.oas.annotations.media.Schema;

/** contracts/api.md: Certification = { id, membershipId, date, status, uploadedAt, photoUrl, canReject }. */
@Schema(name = "Certification", description = "인증 한 건")
public record CertificationResponse(
		@Schema(description = "인증 id", example = "12") Long id,
		@Schema(description = "올린 사람의 구성원 자격 id", example = "3") Long membershipId,
		@Schema(description = "인증한 날(한국 시간). 서버가 사진을 모두 받은 시각의 날짜", example = "2026-11-26") LocalDate date,
		@Schema(description = "APPROVED(인정) / REJECTED(반려)") CertificationStatus status,
		@Schema(description = "올린 시각(ISO 8601, 한국 시간)", example = "2026-11-26T08:30:00+09:00") OffsetDateTime uploadedAt,
		@Schema(description = "사진 주소. <img src>에 그대로 넣는다. 같은 그룹 구성원만 받을 수 있다",
				example = "/api/certifications/12/photo") String photoUrl,
		@Schema(description = "지금 보는 사람이 이 인증을 반려할 수 있는가. 보는 사람이 방장이고, 남이 올린 인정(APPROVED) 인증이며, "
				+ "오늘이 그룹 시작일 ~ 종료 다음 날 안일 때만 true. 화면은 true일 때만 반려 버튼을 보여 준다",
				example = "true") boolean canReject) {

	public static CertificationResponse of(Certification certification, boolean canReject) {
		return new CertificationResponse(certification.getId(), certification.getMembership().getId(),
				certification.getCertDate(), certification.getStatus(),
				certification.getUploadedAt().atZone(ClockConfig.ZONE).toOffsetDateTime(),
				"/api/certifications/" + certification.getId() + "/photo", canReject);
	}

}
