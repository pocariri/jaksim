package com.jaksim.board;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.jaksim.board.dto.Board;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/** PC 현황판 API (contracts/api.md "PC 현황판"). 로그인이 필요하다. */
@Tag(name = "PC 현황판", description = "달력형 표, 순위, 누적 벌금, 공동 기금, 정산 내역")
@RestController
public class BoardController {

	private final BoardService boardService;

	public BoardController(BoardService boardService) {
		this.boardService = boardService;
	}

	@Operation(summary = "현황판",
			description = "시작일~종료일의 구성원별·날짜별 상태, 순위, 사람별 누적 벌금, 공동 기금, 정산 내역(최신순)을 준다. "
					+ "인증된 칸의 certificationId로 사진을 받는다. 구성원이 아니면 403, 없는 그룹 404")
	@GetMapping("/api/groups/{groupId}/board")
	public Board board(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId) {
		return boardService.board(userId, groupId);
	}

}
