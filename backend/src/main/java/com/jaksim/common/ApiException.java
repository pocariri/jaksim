package com.jaksim.common;

/** 서비스가 던지면 GlobalExceptionHandler가 {code, message}와 ErrorCode의 HTTP 상태로 바꿔 내보낸다. */
public class ApiException extends RuntimeException {

	private final ErrorCode errorCode;

	public ApiException(ErrorCode errorCode) {
		this(errorCode, errorCode.getMessage());
	}

	public ApiException(ErrorCode errorCode, String message) {
		super(message);
		this.errorCode = errorCode;
	}

	public ErrorCode getErrorCode() {
		return errorCode;
	}

}
