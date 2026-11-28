// 로그인·가입 화면에서 쓰는 이동 규칙
// - RequireAuth가 로그인 화면으로 보낼 때 원래 가려던 주소를 location.state.from에 담는다.
// - 로그인(가입)한 뒤에는 그 주소로, 없으면 /groups로 보낸다.
// - 이미 로그인한 사람이 /login, /signup에 오면 /groups로 보낸다(state.from이 없으므로 같은 규칙).
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { fetchMe, meQueryKey } from '../api/auth'
import type { Me } from '../api/types'

interface FromState {
  from?: { pathname?: unknown; search?: unknown; hash?: unknown }
}

const AUTH_PATHS = ['/login', '/signup']

/** location.state에서 돌아갈 주소를 꺼낸다. 앱 안의 주소가 아니면 /groups. */
export function redirectTarget(state: unknown): string {
  const from = (state as FromState | null)?.from
  const pathname = from?.pathname
  if (typeof pathname !== 'string' || !pathname.startsWith('/') || pathname.startsWith('//')) {
    return '/groups'
  }
  if (AUTH_PATHS.includes(pathname)) return '/groups'
  const search = typeof from?.search === 'string' ? from.search : ''
  const hash = typeof from?.hash === 'string' ? from.hash : ''
  return `${pathname}${search}${hash}`
}

/** 내 정보(로그인 여부). 401이면 isError, 로그인했으면 data가 있다. */
export function useMeQuery() {
  return useQuery({
    queryKey: meQueryKey,
    queryFn: ({ signal }) => fetchMe(signal),
  })
}

/** 로그인·가입에 성공하면 앞 사람의 데이터를 지우고 내 정보를 넣는다. 화면은 내 정보가 생기면 이동한다. */
export function useSetLoggedIn() {
  const queryClient = useQueryClient()
  return (me: Me) => {
    queryClient.removeQueries({ predicate: (query) => query.queryKey[0] !== meQueryKey[0] })
    queryClient.setQueryData(meQueryKey, me)
  }
}
