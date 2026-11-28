package com.jaksim.board;

import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RestController;

import com.jaksim.board.dto.Today;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 폰 화면 API (contracts/api.md "폰 화면"). 로그인이 필요하다. */
@Tag(name = "폰 화면", description = "오늘의 목표, 내 인증 상태, 친구들의 오늘 사진과 미인증자")
@RestController
public class TodayController {

	private final TodayService todayService;

	public TodayController(TodayService todayService) {
		this.todayService = todayService;
	}

	@Operation(summary = "오늘 화면",
			description = "오늘(한국 시간)의 목표, 내 상태, 구성원 모두의 오늘 상태와 인정된 사진을 준다. "
					+ "canUpload가 false면 사진 올리기 버튼을 감춘다(기간이 아니거나 이미 인증함). "
					+ "구성원이 아니면 403, 없는 그룹 404")
	@GetMapping("/api/groups/{groupId}/today")
	public Today today(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId) {
		return todayService.today(userId, groupId);
	}

}
