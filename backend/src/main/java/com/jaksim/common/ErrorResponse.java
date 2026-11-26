package com.jaksim.common;

/** 모든 오류 응답의 본문: {@code {"code": "...", "message": "..."}} */
public record ErrorResponse(String code, String message) {

	public static ErrorResponse of(ErrorCode errorCode) {
		return new ErrorResponse(errorCode.name(), errorCode.getMessage());
	}

}
