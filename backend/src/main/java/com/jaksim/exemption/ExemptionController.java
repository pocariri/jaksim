package com.jaksim.exemption;

import java.util.List;

import jakarta.validation.Valid;

import org.springframework.http.HttpStatus;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.ResponseStatus;
import org.springframework.web.bind.annotation.RestController;

import com.jaksim.exemption.dto.CreateExemptionRequest;
import com.jaksim.exemption.dto.ExemptionResponse;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.ArraySchema;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 사정 면제 (contracts/api.md "사정 면제"). 모두 로그인이 필요하다. */
@Tag(name = "면제", description = "사정이 있는 날의 면제 신청, 목록, 방장의 승인·거절. 먼저 계정 API로 로그인하고 그룹을 만들거나 참여한다")
@RestController
@RequestMapping("/api")
public class ExemptionController {

	private static final String EXAMPLE_PENDING = """
			{"id": 7, "membershipId": 3, "displayName": "밥", "date": "2026-11-27", "reason": "병원 진료",
			 "status": "PENDING", "createdAt": "2026-11-26T09:00:00+09:00", "decidedAt": null}""";

	private static final String EXAMPLE_APPROVED = """
			{"id": 7, "membershipId": 3, "displayName": "밥", "date": "2026-11-27", "reason": "병원 진료",
			 "status": "APPROVED", "createdAt": "2026-11-26T09:00:00+09:00", "decidedAt": "2026-11-26T10:00:00+09:00"}""";

	private static final String EXAMPLE_REJECTED = """
			{"id": 7, "membershipId": 3, "displayName": "밥", "date": "2026-11-27", "reason": "병원 진료",
			 "status": "REJECTED", "createdAt": "2026-11-26T09:00:00+09:00", "decidedAt": "2026-11-26T10:00:00+09:00"}""";

	private final ExemptionService exemptionService;

	public ExemptionController(ExemptionService exemptionService) {
		this.exemptionService = exemptionService;
	}

	@Operation(summary = "면제 신청 목록",
			description = "방장은 그룹의 모든 신청, 구성원은 자기 신청만 받는다. 최근에 낸 순이다. "
					+ "처리 기간(그룹 종료 다음 날 끝, 한국 시간 23:59)이 지나도록 대기 중이던 신청은 REJECTED(decidedAt null)로 내려 준다. "
					+ "구성원이 아니면 403, 없는 그룹 404")
	@ApiResponse(responseCode = "200", description = "면제 신청 목록",
			content = @Content(mediaType = "application/json",
					array = @ArraySchema(schema = @Schema(implementation = ExemptionResponse.class)),
					examples = @ExampleObject(value = "[" + EXAMPLE_PENDING + "]")))
	@GetMapping("/groups/{groupId}/exemptions")
	public List<ExemptionResponse> list(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId) {
		return exemptionService.list(userId, groupId);
	}

	@Operation(summary = "면제 신청하기",
			description = "오늘이나 앞으로의 그룹 기간 날짜를 사유(1~100자)와 함께 신청한다. 신청은 대기(PENDING)로 기록되고, "
					+ "방장 본인의 신청은 바로 승인(APPROVED)된다. 승인된 날은 인증하지 않아도 벌금이 붙지 않는다. "
					+ "신청은 그룹 시작일부터 종료일까지 할 수 있다. 성공하면 커밋 뒤 그 그룹에 changed 알림이 간다. "
					+ "날짜·사유가 없거나 형식이 틀림, 사유 100자 초과 400 INVALID_INPUT, "
					+ "지난 날짜 400 INVALID_INPUT(\"지난 날짜는 면제를 신청할 수 없어요.\"), "
					+ "오늘이 그룹 기간이 아니거나 날짜가 종료일보다 뒤 409 OUT_OF_PERIOD, "
					+ "같은 날에 대기·승인된 신청이 있음 409 ALREADY_REQUESTED(거절된 날은 다시 신청할 수 있다), "
					+ "그날 인정된 인증이 있음 409 ALREADY_CERTIFIED, 구성원이 아니면 403, 없는 그룹 404")
	@ApiResponse(responseCode = "201", description = "만든 신청",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = ExemptionResponse.class),
					examples = @ExampleObject(value = EXAMPLE_PENDING)))
	@ApiResponse(responseCode = "400", description = "입력 오류, 지난 날짜",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
					{"code": "INVALID_INPUT", "message": "지난 날짜는 면제를 신청할 수 없어요."}""")))
	@ApiResponse(responseCode = "409", description = "기간 밖, 중복 신청, 인증한 날",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
					{"code": "ALREADY_REQUESTED", "message": "이미 면제를 신청한 날이에요."}""")))
	@PostMapping("/groups/{groupId}/exemptions")
	@ResponseStatus(HttpStatus.CREATED)
	public ExemptionResponse apply(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId,
			@Valid @RequestBody CreateExemptionRequest request) {
		return exemptionService.apply(userId, groupId, request);
	}

	@Operation(summary = "면제 승인하기",
			description = "방장이 대기 중인 신청을 승인한다. 요청 본문은 없다. 그날이 이미 정산돼 벌금이 붙어 있으면 그 벌금이 취소된다"
					+ "(정산 내역에는 취소 표시로 남는다). 그룹 시작일부터 종료 다음 날 끝(한국 시간 23:59)까지 할 수 있다. "
					+ "성공하면 커밋 뒤 그 그룹에 changed 알림이 간다. "
					+ "없는 신청 404 NOT_FOUND, 구성원이 아니거나 방장이 아님 403 FORBIDDEN, "
					+ "처리 기간이 지남 409 OUT_OF_PERIOD, 이미 승인·거절됨 409 ALREADY_DECIDED")
	@ApiResponse(responseCode = "200", description = "승인된 신청",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = ExemptionResponse.class),
					examples = @ExampleObject(value = EXAMPLE_APPROVED)))
	@ApiResponse(responseCode = "409", description = "처리 기간이 지남, 이미 처리됨",
			content = @Content(mediaType = "application/json", examples = @ExampleObject(value = """
					{"code": "ALREADY_DECIDED", "message": "이미 처리된 면제 신청이에요."}""")))
	@PostMapping("/exemptions/{exemptionId}/approve")
	public ExemptionResponse approve(@AuthenticationPrincipal Long userId,
			@Parameter(description = "면제 신청 id", example = "7") @PathVariable Long exemptionId) {
		return exemptionService.approve(userId, exemptionId);
	}

	@Operation(summary = "면제 거절하기",
			description = "방장이 대기 중인 신청을 거절한다. 요청 본문은 없다. 거절된 날은 평소처럼 인증이 필요하고, 같은 날짜로 다시 신청할 수 있다. "
					+ "화면 문구는 \"거절\"이다(인증의 \"반려\"와 구분). 승인과 같은 기간에만 할 수 있다. "
					+ "성공하면 커밋 뒤 그 그룹에 changed 알림이 간다. "
					+ "없는 신청 404 NOT_FOUND, 구성원이 아니거나 방장이 아님 403 FORBIDDEN, "
					+ "처리 기간이 지남 409 OUT_OF_PERIOD, 이미 승인·거절됨 409 ALREADY_DECIDED")
	@ApiResponse(responseCode = "200", description = "거절된 신청",
			content = @Content(mediaType = "application/json", schema = @Schema(implementation = ExemptionResponse.class),
					examples = @ExampleObject(value = EXAMPLE_REJECTED)))
	@PostMapping("/exemptions/{exemptionId}/reject")
	public ExemptionResponse reject(@AuthenticationPrincipal Long userId,
			@Parameter(description = "면제 신청 id", example = "7") @PathVariable Long exemptionId) {
		return exemptionService.reject(userId, exemptionId);
	}

}
