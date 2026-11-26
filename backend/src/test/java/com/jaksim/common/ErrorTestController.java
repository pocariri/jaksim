package com.jaksim.common;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;

import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/** 오류 응답 형식을 확인하기 위한 테스트 전용 컨트롤러. */
@RestController
@RequestMapping("/api/test-errors")
class ErrorTestController {

	record NameRequest(@NotBlank(message = "이름을 입력해 주세요.") String name) {
	}

	@GetMapping("/not-found")
	void notFound() {
		throw new ApiException(ErrorCode.NOT_FOUND);
	}

	@GetMapping("/forbidden")
	void forbidden() {
		throw new ApiException(ErrorCode.FORBIDDEN, "방장만 할 수 있어요.");
	}

	@PostMapping("/validate")
	String validate(@Valid @RequestBody NameRequest request) {
		return request.name();
	}

	@GetMapping("/number")
	int number(@RequestParam int value) {
		return value;
	}

	@GetMapping("/too-large")
	void tooLarge() {
		throw new MaxUploadSizeExceededException(10 * 1024 * 1024);
	}

	@GetMapping("/boom")
	void boom() {
		throw new IllegalStateException("내부 정보가 담긴 메시지");
	}

}
