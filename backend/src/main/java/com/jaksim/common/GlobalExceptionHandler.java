package com.jaksim.common;

import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatusCode;
import org.springframework.http.ResponseEntity;
import org.springframework.validation.FieldError;
import org.springframework.web.bind.MethodArgumentNotValidException;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.context.request.WebRequest;
import org.springframework.web.servlet.mvc.method.annotation.ResponseEntityExceptionHandler;

/**
 * 모든 오류를 contracts/api.md "공통"의 {code, message} 형식으로 바꾼다.
 * Spring MVC가 던지는 표준 예외(형식 오류, 없는 주소, 크기 초과 등)는 부모 클래스가 HTTP 상태를 정하고,
 * 여기서는 본문만 바꾼다.
 */
@RestControllerAdvice
public class GlobalExceptionHandler extends ResponseEntityExceptionHandler {

	private static final Logger log = LoggerFactory.getLogger(GlobalExceptionHandler.class);

	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ErrorResponse> handleApiException(ApiException e) {
		ErrorCode errorCode = e.getErrorCode();
		return ResponseEntity.status(errorCode.getStatus())
			.body(new ErrorResponse(errorCode.name(), e.getMessage()));
	}

	@ExceptionHandler(Exception.class)
	public ResponseEntity<ErrorResponse> handleUnexpected(Exception e) {
		log.error("처리하지 못한 예외", e);
		return ResponseEntity.status(ErrorCode.INTERNAL_ERROR.getStatus())
			.body(ErrorResponse.of(ErrorCode.INTERNAL_ERROR));
	}

	@Override
	protected ResponseEntity<Object> handleMethodArgumentNotValid(MethodArgumentNotValidException ex,
			HttpHeaders headers, HttpStatusCode status, WebRequest request) {
		FieldError fieldError = ex.getBindingResult().getFieldError();
		String message = (fieldError != null && fieldError.getDefaultMessage() != null)
				? fieldError.getDefaultMessage()
				: ErrorCode.INVALID_INPUT.getMessage();
		return ResponseEntity.status(ErrorCode.INVALID_INPUT.getStatus())
			.headers(headers)
			.body(new ErrorResponse(ErrorCode.INVALID_INPUT.name(), message));
	}

	@Override
	protected ResponseEntity<Object> handleExceptionInternal(Exception ex, Object body, HttpHeaders headers,
			HttpStatusCode statusCode, WebRequest request) {
		return ResponseEntity.status(statusCode)
			.headers(headers)
			.body(ErrorResponse.of(errorCodeFor(statusCode)));
	}

	private static ErrorCode errorCodeFor(HttpStatusCode statusCode) {
		if (statusCode.value() == 404) {
			return ErrorCode.NOT_FOUND;
		}
		if (statusCode.value() == 413) {
			return ErrorCode.FILE_TOO_LARGE;
		}
		if (statusCode.is4xxClientError()) {
			return ErrorCode.INVALID_INPUT;
		}
		return ErrorCode.INTERNAL_ERROR;
	}

}
