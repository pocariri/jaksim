package com.jaksim.group;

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

import com.jaksim.group.dto.CreateGroupRequest;
import com.jaksim.group.dto.GroupDetail;
import com.jaksim.group.dto.GroupSummary;
import com.jaksim.group.dto.JoinGroupRequest;

import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.tags.Tag;

/** 그룹 API (contracts/api.md "그룹"). 모두 로그인이 필요하다. */
@Tag(name = "그룹", description = "그룹 만들기, 초대 코드로 참여, 내 그룹 목록, 그룹 상세. 먼저 계정 API로 로그인한다")
@RestController
@RequestMapping("/api/groups")
public class GroupController {

	private final GroupService groupService;

	public GroupController(GroupService groupService) {
		this.groupService = groupService;
	}

	@Operation(summary = "내 그룹 목록", description = "내가 속한 그룹만 나온다")
	@GetMapping
	public List<GroupSummary> myGroups(@AuthenticationPrincipal Long userId) {
		return groupService.myGroups(userId);
	}

	@Operation(summary = "그룹 만들기",
			description = "만든 사람이 방장이 되고 초대 코드가 나온다. 시작일은 오늘이거나 그 뒤, 종료일은 시작일과 같거나 그 뒤, "
					+ "하루 벌금은 1원 이상, 상한은 비워 두거나 하루 벌금 이상. 맞지 않으면 400")
	@PostMapping
	@ResponseStatus(HttpStatus.CREATED)
	public GroupDetail create(@AuthenticationPrincipal Long userId, @Valid @RequestBody CreateGroupRequest request) {
		return groupService.create(userId, request);
	}

	@Operation(summary = "초대 코드로 참여",
			description = "받은 초대 코드는 앞뒤 공백을 없애고 대문자로 바꿔서 찾는다(\" ab12cd34 \"도 AB12CD34로 찾는다). "
					+ "이미 구성원이면 그대로 200. 없는 코드 404 INVITE_CODE_NOT_FOUND, "
					+ "종료일이 지난 그룹 409 GROUP_ENDED, 20명이 찬 그룹 409 GROUP_FULL")
	@PostMapping("/join")
	public GroupDetail join(@AuthenticationPrincipal Long userId, @Valid @RequestBody JoinGroupRequest request) {
		return groupService.join(userId, request.inviteCode());
	}

	@Operation(summary = "그룹 상세", description = "구성원만 볼 수 있다. 구성원이 아니면 403, 없는 그룹 404")
	@GetMapping("/{groupId}")
	public GroupDetail detail(@AuthenticationPrincipal Long userId,
			@Parameter(description = "그룹 id", example = "1") @PathVariable Long groupId) {
		return groupService.detail(userId, groupId);
	}

}
