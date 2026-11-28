// 폰 화면 API(contracts/api.md "폰 화면"): 오늘 화면 정보, 인증 사진 올리기.
import { get, post } from './client'
import { groupQueryKey } from './groups'
import type { Certification, Today } from './types'

export function todayQueryKey(groupId: number) {
  return [...groupQueryKey(groupId), 'today'] as const
}

/** 구성원이 아니면 403 FORBIDDEN, 없는 그룹이면 404 NOT_FOUND. */
export function fetchToday(groupId: number, signal?: AbortSignal): Promise<Today> {
  return get<Today>(`/api/groups/${groupId}/today`, { signal })
}

/**
 * 오늘 인증 사진을 올린다. multipart/form-data의 'photo' 필드 하나로 보낸다.
 * 기간 아님·이미 인증함 409, 형식 오류 400, 10MB 초과 413. 오류 문장은 ApiError.message에 담긴다.
 */
export function uploadCertification(groupId: number, photo: File): Promise<Certification> {
  const body = new FormData()
  body.append('photo', photo, photo.name)
  return post<Certification>(`/api/groups/${groupId}/certifications`, body)
}
