// 사정 면제 API(contracts/api.md "사정 면제"): 신청 목록, 신청, 방장의 승인·거절.
// API는 인증과 면제 모두 reject / REJECTED를 쓰지만 화면 문구는 면제를 "거절"이라고 쓴다.
import { get, post } from './client'
import { groupQueryKey } from './groups'
import type { CreateExemptionRequest, Exemption } from './types'

export function exemptionsQueryKey(groupId: number) {
  return [...groupQueryKey(groupId), 'exemptions'] as const
}

/**
 * 방장은 그룹 전체, 구성원은 자기 신청만 받는다. 처리 기간이 지난 PENDING은 서버가 REJECTED로 내려 준다.
 * 구성원이 아니면 403, 없는 그룹이면 404.
 */
export function fetchExemptions(groupId: number, signal?: AbortSignal): Promise<Exemption[]> {
  return get<Exemption[]>(`/api/groups/${groupId}/exemptions`, { signal })
}

/**
 * 면제를 신청한다. 방장 본인의 신청은 바로 APPROVED로 돌아온다.
 * 지난 날짜 400, 같은 날 대기·승인 신청이 있음·이미 인증한 날·기간 밖 409. 오류 문장은 ApiError.message에 담긴다.
 */
export function createExemption(groupId: number, body: CreateExemptionRequest): Promise<Exemption> {
  return post<Exemption>(`/api/groups/${groupId}/exemptions`, body)
}

/** 방장만(아니면 403). 처리 기간 밖 409. */
export function approveExemption(exemptionId: number): Promise<Exemption> {
  return post<Exemption>(`/api/exemptions/${exemptionId}/approve`)
}

/** 방장만(아니면 403). 화면에서는 "거절"이라고 쓴다. */
export function rejectExemption(exemptionId: number): Promise<Exemption> {
  return post<Exemption>(`/api/exemptions/${exemptionId}/reject`)
}
