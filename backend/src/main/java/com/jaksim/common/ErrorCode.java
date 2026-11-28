package com.jaksim.common;

import org.springframework.http.HttpStatus;

/**
 * 오류 응답의 code 값과 HTTP 상태, 화면에 그대로 보여 줄 기본 문장 (contracts/api.md "공통").
 * 기능별 코드(LOGIN_ID_TAKEN 등)는 그 기능을 만들 때 더한다.
 */
public enum ErrorCode {

	INVALID_INPUT(HttpStatus.BAD_REQUEST, "입력값이 올바르지 않아요."),
	UNAUTHORIZED(HttpStatus.UNAUTHORIZED, "로그인이 필요해요."),
	FORBIDDEN(HttpStatus.FORBIDDEN, "권한이 없어요."),
	NOT_FOUND(HttpStatus.NOT_FOUND, "찾을 수 없어요."),
	FILE_TOO_LARGE(HttpStatus.PAYLOAD_TOO_LARGE, "파일이 10MB를 넘어요."),
	INTERNAL_ERROR(HttpStatus.INTERNAL_SERVER_ERROR, "서버에 문제가 생겼어요. 잠시 뒤 다시 시도해 주세요."),

	// 계정
	LOGIN_ID_TAKEN(HttpStatus.CONFLICT, "이미 쓰이고 있는 아이디예요."),
	BAD_CREDENTIALS(HttpStatus.UNAUTHORIZED, "아이디 또는 비밀번호가 맞지 않아요."),

	// 그룹
	INVITE_CODE_NOT_FOUND(HttpStatus.NOT_FOUND, "초대 코드가 올바르지 않아요."),
	GROUP_ENDED(HttpStatus.CONFLICT, "기간이 끝난 그룹에는 참여할 수 없어요."),
	GROUP_FULL(HttpStatus.CONFLICT, "구성원이 20명이라 더 참여할 수 없어요."),

	// 인증
	OUT_OF_PERIOD(HttpStatus.CONFLICT, "그룹 기간이 아니라 인증할 수 없어요."),
	ALREADY_CERTIFIED(HttpStatus.CONFLICT, "오늘은 이미 인증했어요."),

	// 반려
	CANNOT_REJECT_OWN(HttpStatus.CONFLICT, "내 인증은 반려할 수 없어요."),
	ALREADY_REJECTED(HttpStatus.CONFLICT, "이미 반려된 인증이에요."),

	// 면제
	ALREADY_REQUESTED(HttpStatus.CONFLICT, "이미 면제를 신청한 날이에요."),
	ALREADY_DECIDED(HttpStatus.CONFLICT, "이미 처리된 면제 신청이에요."),

	// 정산
	SETTLE_DATE_NOT_PAST(HttpStatus.BAD_REQUEST, "정산은 어제 날짜까지만 할 수 있어요.");

	private final HttpStatus status;
	private final String message;

	ErrorCode(HttpStatus status, String message) {
		this.status = status;
		this.message = message;
	}

	public HttpStatus getStatus() {
		return status;
	}

	public String getMessage() {
		return message;
	}

}
