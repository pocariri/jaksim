// 그룹 API(contracts/api.md "그룹"): 내 그룹 목록, 그룹 만들기, 초대 코드로 참여.
import { get, post } from './client'
import type { CreateGroupRequest, GroupDetail, GroupSummary, JoinGroupRequest } from './types'

export const groupsQueryKey = ['groups'] as const

/**
 * 그룹 하나에 딸린 조회의 query key 앞부분. today, board(그리고 이후의 exemptions)는 모두 이것으로 시작해야 한다.
 * 실시간 알림(useGroupEvents)은 이 key로 그 그룹의 조회를 한꺼번에 다시 불러온다.
 */
export function groupQueryKey(groupId: number) {
  return ['group', groupId] as const
}

export function groupDetailQueryKey(groupId: number) {
  return [...groupQueryKey(groupId), 'detail'] as const
}

/** 그룹 하나의 정보(하루 벌금, 상한 등). 구성원이 아니면 403 FORBIDDEN, 없는 그룹이면 404 NOT_FOUND. */
export function fetchGroup(groupId: number, signal?: AbortSignal): Promise<GroupDetail> {
  return get<GroupDetail>(`/api/groups/${groupId}`, { signal })
}

/** 내가 속한 그룹. 최근에 참여한 순. */
export function fetchGroups(signal?: AbortSignal): Promise<GroupSummary[]> {
  return get<GroupSummary[]>('/api/groups', { signal })
}

/** 만든 사람이 방장이 된다. fineCap을 빼면 상한 없는 그룹이다. */
export function createGroup(body: CreateGroupRequest): Promise<GroupDetail> {
  return post<GroupDetail>('/api/groups', body)
}

/**
 * 초대 코드는 서버가 앞뒤 공백을 없애고 대문자로 바꾼 뒤 찾으므로 입력한 그대로 보낸다.
 * 이미 구성원이면 그대로 200. 없는 코드 404, 종료된 그룹·정원 초과 409.
 */
export function joinGroup(body: JoinGroupRequest): Promise<GroupDetail> {
  return post<GroupDetail>('/api/groups/join', body)
}

/** GroupDetail에서 목록 한 줄에 필요한 값만 뽑는다(만든 직후·참여 직후 목록을 바로 고치는 데 쓴다). */
export function toSummary(group: GroupDetail): GroupSummary {
  const { id, goal, startDate, endDate, phase, myRole, memberCount } = group
  return { id, goal, startDate, endDate, phase, myRole, memberCount }
}
