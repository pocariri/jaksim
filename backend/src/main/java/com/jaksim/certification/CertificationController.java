package com.jaksim.certification;

import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestPart;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import com.jaksim.certification.dto.CertificationResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 인증 올리기, 사진 내려 주기, 반려 (contracts/api.md "폰 화면"). 모두 로그인이 필요하다. */
@Tag(name = "인증", description = "오늘의 인증 사진 올리기, 사진 받기, 방장의 반려. 먼저 계정 API로 로그인하고 그룹을 만들거나 참여한다")
@RestController
@RequestMapping("/api")
public class CertificationController {

	private final CertificationService certificationService;

	public CertificationController(CertificationService certificationService) {
		this.certificationService = certificationService;
	}

	@Operation(summary = "오늘의 인증 사진 올리기",
			description = "multipart/form-data의 photo 칸에 사진 한 장을 담는다. 올리면 바로 인정(APPROVED)된다. "
					+ "날짜는 서버가 사진을 모두 받은 시각(한국 시간)으로 정한다. "
					+ "JPEG·PNG·WebP만 받으며 파일 앞부분 바이트로 판별한다(확장자·Content-Type은 보지 않는다). "
					+ "형식 오류·photo 칸 없음 400 INVALID_INPUT, 10MB 초과 413 FILE_TOO_LARGE, "
					+ "그룹 기간(시작일~종료일)이 아님 409 OUT_OF_PERIOD, 오늘 이미 인정된 인증이 있음 409 ALREADY_CERTIFIED, "
					+ "구성원이 아니면 403, 없는 그룹 404")
	@PostMapping(path = "/groups/{groupId}/certifications", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
	@ResponseStatus(HttpStatus.CREATED)
	public CertificationResponse upload(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId,
			@Parameter(description = "인증 사진(JPEG·PNG·WebP, 10MB 이하)") @RequestPart("photo") MultipartFile photo) {
		return certificationService.upload(userId, groupId, photo);
	}

	@Operation(summary = "인증 사진 받기",
			description = "같은 그룹 구성원만 받을 수 있다. 반려된 사진은 올린 본인과 방장만 받을 수 있다(다른 구성원은 403). "
					+ "구성원이 아니면 403, 없는 인증 404. 응답 Content-Type은 올린 사진의 형식(image/jpeg, image/png, image/webp)이다")
	@ApiResponse(responseCode = "200", description = "사진 내용",
			content = @Content(mediaType = "image/*", schema = @Schema(type = "string", format = "binary")))
	@GetMapping("/certifications/{certId}/photo")
	public ResponseEntity<byte[]> photo(@AuthenticationPrincipal Long userId,
			@Parameter(description = "인증 id", example = "12") @PathVariable Long certId) {
		CertificationService.Photo photo = certificationService.photo(userId, certId);
		return ResponseEntity.ok().contentType(MediaType.parseMediaType(photo.contentType())).body(photo.data());
	}

	@Operation(summary = "인증 반려하기",
			description = "방장이 다른 구성원의 인증을 \"인정 안 함\"(REJECTED)으로 되돌린다. 요청 본문은 없다. "
					+ "응답은 반려된 인증(status REJECTED, canReject false)이다. "
					+ "반려된 날이 오늘이면 그 구성원은 자정 전까지 다시 올릴 수 있고, 다시 올리지 않으면 자정 정산 때 사유 REJECTED 벌금이 붙는다. "
					+ "이미 정산이 끝난 지난 날짜를 반려하면 그 자리에서 사유 REJECTED 벌금이 붙는다(상한에 닿았으면 기록만 남고 누적 벌금은 그대로). "
					+ "반려는 되돌릴 수 없다. 그룹 시작일부터 종료 다음 날 끝(한국 시간 23:59)까지 할 수 있다. "
					+ "성공하면 커밋 뒤 그 그룹에 changed 알림이 간다. "
					+ "없는 인증 404 NOT_FOUND, 구성원이 아니거나 방장이 아님 403 FORBIDDEN, "
					+ "방장 본인 인증 409 CANNOT_REJECT_OWN, 반려 기간이 지남 409 OUT_OF_PERIOD, 이미 반려됨 409 ALREADY_REJECTED")
	@ApiResponse(responseCode = "200", description = "반려된 인증",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = CertificationResponse.class),
					examples = @ExampleObject(value = """
							{"id": 12, "membershipId": 3, "date": "2026-11-26", "status": "REJECTED",
							 "uploadedAt": "2026-11-26T08:30:00+09:00", "photoUrl": "/api/certifications/12/photo",
							 "canReject": false}""")))
	@ApiResponse(responseCode = "409", description = "본인 인증, 반려 기간이 지남, 이미 반려됨",
			content = @Content(mediaType = "application/json",
					examples = @ExampleObject(value = """
							{"code": "CANNOT_REJECT_OWN", "message": "내 인증은 반려할 수 없어요."}""")))
	@PostMapping("/certifications/{certId}/reject")
	public CertificationResponse reject(@AuthenticationPrincipal Long userId,
			@Parameter(description = "반려할 인증 id", example = "12") @PathVariable Long certId) {
		return certificationService.reject(userId, certId);
	}

}
