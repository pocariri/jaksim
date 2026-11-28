// 로그인한 사람만 볼 수 있는 화면을 감싼다. GET /api/auth/me로 판단한다.
// - 확인 중: 불러오는 중 표시(화면 낭독기에도 알린다)
// - 401: /login으로 보낸다. 돌아올 주소는 location.state.from에 담는다.
// - 그 밖의 오류(서버에 닿지 못함 등): 로그인 화면으로 보내지 않고 다시 시도할 수 있게 한다.
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { fetchMe, meQueryKey } from '../api/auth'
import { ApiError, setUnauthorizedHandler } from '../api/client'
import { AppHeader } from './AppHeader'
import { Button } from './Button'
import { Spinner } from './Spinner'

export function RequireAuth() {
  const location = useLocation()
  const queryClient = useQueryClient()
  const me = useQuery({
    queryKey: meQueryKey,
    queryFn: ({ signal }) => fetchMe(signal),
  })

  // 다른 API가 401을 받으면(세션 만료 등) 내 정보를 다시 확인해 로그인 화면으로 보낸다.
  useEffect(() => {
    setUnauthorizedHandler(() => {
      void queryClient.resetQueries({ queryKey: meQueryKey })
    })
    return () => setUnauthorizedHandler(null)
  }, [queryClient])

  if (me.isPending) {
    return (
      <main className="flex min-h-screen items-center justify-center">
        <p role="status" className="flex items-center gap-2 text-sm text-ink-sub">
          <Spinner size={20} className="text-accent" />
          불러오는 중
        </p>
      </main>
    )
  }

  if (me.isError) {
    if (me.error instanceof ApiError && me.error.status === 401) {
      return <Navigate to="/login" replace state={{ from: location }} />
    }
    return (
      <main className="flex min-h-screen flex-col items-center justify-center gap-4 px-4 text-center">
        <p role="alert" className="text-base text-ink">
          {me.error.message}
        </p>
        <Button
          variant="secondary"
          size="small"
          loading={me.isFetching}
          onClick={() => void me.refetch()}
        >
          다시 시도
        </Button>
      </main>
    )
  }

  return (
    <div className="flex min-h-screen flex-col">
      <AppHeader me={me.data} />
      <main className="flex-1">
        <Outlet />
      </main>
    </div>
  )
}
