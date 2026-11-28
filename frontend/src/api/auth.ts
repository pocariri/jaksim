// 계정 API(contracts/api.md "계정"): 내 정보, 로그인, 가입, 로그아웃.
import { get, post } from './client'
import type { LoginRequest, Me, SignupRequest } from './types'

export const meQueryKey = ['auth', 'me'] as const

/** 로그인하지 않았으면 401 ApiError를 던진다. 401이 정상 흐름이라 전역 401 처리는 부르지 않는다. */
export function fetchMe(signal?: AbortSignal): Promise<Me> {
  return get<Me>('/api/auth/me', { signal, skipUnauthorizedHandler: true })
}

/**
 * 로그인한 화면 안에서 세션이 살아 있는지 확인한다(실시간 연결을 다시 열기 전 등).
 * fetchMe와 달리 401이면 등록된 전역 401 처리(RequireAuth: 로그인 화면으로 보내기)를 부른다.
 */
export function checkSession(signal?: AbortSignal): Promise<Me> {
  return get<Me>('/api/auth/me', { signal })
}

/** 비밀번호가 틀리면 401 BAD_CREDENTIALS. 화면에서 처리하므로 전역 401 처리는 부르지 않는다. */
export function login(body: LoginRequest): Promise<Me> {
  return post<Me>('/api/auth/login', body, { skipUnauthorizedHandler: true })
}

/** 가입하면 바로 로그인 상태가 된다(201 Me). 아이디 중복은 409 LOGIN_ID_TAKEN. */
export function signup(body: SignupRequest): Promise<Me> {
  return post<Me>('/api/auth/signup', body)
}

/** 이미 로그아웃된 상태면 401이 온다. 쓰는 쪽에서 로그아웃된 것으로 본다. */
export function logout(): Promise<void> {
  return post<void>('/api/auth/logout', undefined, { skipUnauthorizedHandler: true })
}
