package com.jaksim.realtime;

import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.servlet.mvc.method.annotation.SseEmitter;

import com.jaksim.common.ApiException;
import com.jaksim.common.ErrorResponse;
import com.jaksim.common.GroupAccess;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/**
 * 실시간 알림 (contracts/api.md "실시간 알림 (SSE)").
 * 이 메서드에는 트랜잭션을 걸지 않는다. 구성원 검사(GroupAccess, 읽기 전용 트랜잭션)가 끝나면 DB 연결을 돌려주고,
 * 그 뒤 열려 있는 동안에는 DB를 쓰지 않는다(application.yml의 open-in-view: false와 함께, research.md 5번 "DB 연결").
 */
@Tag(name = "실시간 알림", description = "그룹에 변화가 생기면 열려 있는 화면에 알린다(SSE). 화면은 알림을 받으면 데이터를 다시 불러온다")
@RestController
public class EventsController {

	private final GroupAccess groupAccess;
	private final GroupEventHub hub;

	public EventsController(GroupAccess groupAccess, GroupEventHub hub) {
		this.groupAccess = groupAccess;
		this.hub = hub;
	}

	@Operation(summary = "그룹 알림 받기(SSE)",
			description = "text/event-stream 연결을 열어 둔다. 구성원만 연결할 수 있다. 로그인 안 함 401, 구성원이 아니면 403, 없는 그룹 404.\n\n"
					+ "- 연결 직후 `retry: 2000`(끊기면 2초 뒤 다시 연결)을 보낸다.\n"
					+ "- 그룹에 변화(참여, 인증, 정산 등)가 DB에 커밋된 뒤 `event: changed`를 보낸다. 본문은 비어 있다(`data:` 빈 줄). "
					+ "정산은 새 벌금이 0건이어도 처리한 그룹마다 보낸다.\n"
					+ "- 30초마다 주석 줄 `: ping`을 보내 연결을 유지한다.\n"
					+ "- 연결은 30분이 지나면 서버가 닫는다. 브라우저는 다시 연결하고, 화면은 다시 연결될 때 데이터를 다시 불러온다.\n\n"
					+ "Swagger의 실행 버튼으로는 응답이 끝나지 않아 내용이 보이지 않을 수 있다. "
					+ "`curl -N -b 'JSESSIONID=…' http://localhost/api/groups/1/events`로 확인한다.")
	@GetMapping(path = "/api/groups/{groupId}/events", produces = MediaType.TEXT_EVENT_STREAM_VALUE)
	public SseEmitter events(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId) {
		groupAccess.requireMember(userId, groupId);
		return hub.subscribe(groupId);
	}

	/**
	 * 403·404를 다른 그룹 API와 같은 {code, message} JSON으로 준다. EventSource는 Accept: text/event-stream만 보내므로
	 * 형식을 미리 정하지 않으면 JSON을 쓸 수 없다며 오류 응답 자체가 실패한다. 그래서 Content-Type을 직접 정한다.
	 */
	@ExceptionHandler(ApiException.class)
	public ResponseEntity<ErrorResponse> handleApiException(ApiException e) {
		return ResponseEntity.status(e.getErrorCode().getStatus())
			.contentType(MediaType.APPLICATION_JSON)
			.body(new ErrorResponse(e.getErrorCode().name(), e.getMessage()));
	}

}
