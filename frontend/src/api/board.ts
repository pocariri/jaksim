// PC 현황판 API(contracts/api.md "PC 현황판"): 달력형 표, 순위, 사람별 벌금, 기금, 정산 내역.
import { get } from './client'
import { groupQueryKey } from './groups'
import type { Board } from './types'

export function boardQueryKey(groupId: number) {
  return [...groupQueryKey(groupId), 'board'] as const
}

/** 구성원이 아니면 403 FORBIDDEN, 없는 그룹이면 404 NOT_FOUND. */
export function fetchBoard(groupId: number, signal?: AbortSignal): Promise<Board> {
  return get<Board>(`/api/groups/${groupId}/board`, { signal })
}

/**
 * 현황판 칸의 사진 주소. Board에는 사진 주소가 없고 certificationId만 오므로,
 * 폰 화면 API의 photoUrl과 같은 형식(contracts/api.md "폰 화면")으로 만든다.
 */
export function certificationPhotoUrl(certificationId: number): string {
  return `/api/certifications/${certificationId}/photo`
}
