// API 호출 공통 코드. 모든 요청은 같은 출처의 '/api...' 상대 경로로 보내고 세션 쿠키를 함께 보낸다.
import type { ErrorResponse } from './types'

/** '/api'로 시작하는 주소만 받는다. */
export type ApiPath = `/api/${string}`

/** 2xx가 아닌 응답이나 네트워크 실패. message는 화면에 그대로 보여 줄 수 있는 한국어 문장이다. */
export class ApiError extends Error {
  readonly status: number
  readonly code: string

  constructor(status: number, code: string, message: string) {
    super(message)
    this.name = 'ApiError'
    this.status = status
    this.code = code
  }
}

/** 서버에 닿지 못했을 때(오프라인, 서버 꺼짐 등) ApiError.status 값 */
export const NETWORK_ERROR_STATUS = 0

const DEFAULT_MESSAGES: Record<number, string> = {
  [NETWORK_ERROR_STATUS]: '서버에 연결하지 못했어요. 인터넷 연결을 확인하고 다시 시도해 주세요.',
  400: '입력한 내용을 다시 확인해 주세요.',
  401: '로그인이 필요해요.',
  403: '이 작업을 할 권한이 없어요.',
  404: '찾는 내용이 없어요.',
  409: '지금은 이 작업을 할 수 없어요.',
  413: '파일이 너무 커요. 10MB 이하로 올려 주세요.',
}
const SERVER_ERROR_MESSAGE = '서버에 문제가 생겼어요. 잠시 뒤 다시 시도해 주세요.'
const UNKNOWN_ERROR_MESSAGE = '요청을 처리하지 못했어요. 잠시 뒤 다시 시도해 주세요.'

function defaultMessage(status: number): string {
  return DEFAULT_MESSAGES[status] ?? (status >= 500 ? SERVER_ERROR_MESSAGE : UNKNOWN_ERROR_MESSAGE)
}

function isErrorResponse(value: unknown): value is ErrorResponse {
  if (typeof value !== 'object' || value === null) return false
  const { code, message } = value as Record<string, unknown>
  return typeof code === 'string' && typeof message === 'string' && message.length > 0
}

// ---------- 401 처리 ----------

type UnauthorizedHandler = (error: ApiError) => void
let unauthorizedHandler: UnauthorizedHandler | null = null

/**
 * 401을 받았을 때 부를 함수를 등록한다(예: 로그인 화면으로 보내기). null을 넘기면 해제한다.
 * 요청 옵션 skipUnauthorizedHandler가 true인 요청은 부르지 않는다.
 */
export function setUnauthorizedHandler(handler: UnauthorizedHandler | null): void {
  unauthorizedHandler = handler
}

// ---------- 요청 ----------

export interface RequestOptions {
  /** JSON으로 보낼 값. FormData를 넘기면 multipart/form-data로 그대로 보낸다. */
  body?: unknown
  /**
   * true면 401이어도 등록한 401 처리 함수를 부르지 않는다(ApiError는 그대로 던진다).
   * GET /api/auth/me(로그인 안 됨), POST /api/auth/login(비밀번호 틀림)처럼 401이 정상 흐름인 요청에 쓴다.
   */
  skipUnauthorizedHandler?: boolean
  signal?: AbortSignal
}

/** contracts/api.md에는 GET과 POST만 있다. */
export type HttpMethod = 'GET' | 'POST'

/**
 * API를 부르고 응답 본문을 T로 돌려준다. 본문이 없는 응답(204 등)은 undefined를 돌려준다.
 * 2xx가 아니거나 서버에 닿지 못하면 ApiError를 던진다. signal로 취소하면 AbortError를 그대로 던진다.
 */
export async function request<T>(
  method: HttpMethod,
  path: ApiPath,
  options: RequestOptions = {},
): Promise<T> {
  const { body, skipUnauthorizedHandler = false, signal } = options
  const headers: Record<string, string> = { Accept: 'application/json' }
  let requestBody: BodyInit | undefined

  if (body instanceof FormData) {
    // Content-Type은 브라우저가 boundary를 붙여 정한다.
    requestBody = body
  } else if (body !== undefined) {
    headers['Content-Type'] = 'application/json'
    requestBody = JSON.stringify(body)
  }

  let response: Response
  try {
    response = await fetch(path, {
      method,
      headers,
      body: requestBody,
      credentials: 'same-origin',
      signal,
    })
  } catch (error) {
    if (error instanceof DOMException && error.name === 'AbortError') throw error
    throw new ApiError(NETWORK_ERROR_STATUS, 'NETWORK_ERROR', defaultMessage(NETWORK_ERROR_STATUS))
  }

  const data = await readBody(response)

  if (!response.ok) {
    const error = isErrorResponse(data)
      ? new ApiError(response.status, data.code, data.message)
      : new ApiError(response.status, `HTTP_${response.status}`, defaultMessage(response.status))
    if (response.status === 401 && !skipUnauthorizedHandler) unauthorizedHandler?.(error)
    throw error
  }

  return data as T
}

/** JSON 본문이면 읽어서 돌려주고, 본문이 없거나 JSON이 아니면 undefined를 돌려준다. */
async function readBody(response: Response): Promise<unknown> {
  if (response.status === 204 || response.status === 205) return undefined
  const contentType = response.headers.get('Content-Type') ?? ''
  if (!/\bjson\b/i.test(contentType)) return undefined
  const text = await response.text()
  if (text === '') return undefined
  try {
    return JSON.parse(text) as unknown
  } catch {
    return undefined
  }
}

// ---------- 얇은 도우미 ----------

export type RequestOptionsWithoutBody = Omit<RequestOptions, 'body'>

export function get<T>(path: ApiPath, options?: RequestOptionsWithoutBody): Promise<T> {
  return request<T>('GET', path, options)
}

export function post<T>(
  path: ApiPath,
  body?: unknown,
  options?: RequestOptionsWithoutBody,
): Promise<T> {
  return request<T>('POST', path, { ...options, body })
}
