// 로그인한 사람만 볼 수 있는 화면을 감싼다. GET /api/auth/me로 판단한다.
// - 확인 중: 불러오는 중 표시(화면 낭독기에도 알린다)
// - 401: /login으로 보낸다. 돌아올 주소는 location.state.from에 담는다.
// - 그 밖의 오류(서버에 닿지 못함 등): 로그인 화면으로 보내지 않고 다시 시도할 수 있게 한다.
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect } from 'react'
import { Navigate, Outlet, useLocation } from 'react-router'
import { fetchMe, meQueryKey } from '../api/auth'
import { ApiError, setUnauthorizedHandler } from '../api/client'
import { useCurrentGroupId } from '../lib/useCurrentGroupId'
import { AppHeader } from './AppHeader'
import { Button } from './Button'
import { RailNavTopProvider } from './RailNavTopProvider'
import { Rail } from './Rail'
import { Spinner } from './Spinner'
import { TabBar } from './TabBar'

export function RequireAuth() {
  const location = useLocation()
  const groupId = useCurrentGroupId()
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
          <Spinner size={20} className="text-ink" />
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

  // 앱 틀(Figma V12: 현황판 69:7305, 폰은 v12/Header 74:682 + v12/TabBar 74:789)
  // - PC(md 이상): 바깥 배경(bg/window-outer) + 여백 24px + 둥근 창(bg/page, 둥글기 32px, 그림자 없음).
  //   창 왼쪽은 72px 레일(Rail), 오른쪽은 본문. 틀은 화면 높이에 고정하고 본문(main)만 스크롤한다. 탭 줄은 없다.
  // - 폰(md 미만): 창 틀 없이 bg/page 바탕, 위쪽 줄(56px) + 본문. 문서 전체가 스크롤한다.
  //   그룹 안 화면(오늘 인증, 현황판)에서는 아래에 고정 탭 줄(64px + 아래 안전 영역)을 두고, 본문 아래를 그만큼 띄워
  //   마지막 내용이 탭 줄에 가리지 않게 한다. 내 그룹 화면에는 탭 줄이 없다.
  return (
    <RailNavTopProvider>
    <div className="flex min-h-screen flex-col md:h-dvh md:min-h-0 md:bg-outer md:p-6">
      <a
        href="#main"
        onClick={(event) => {
          event.preventDefault()
          document.getElementById('main')?.focus()
        }}
        className="sr-only z-50 rounded-lg bg-surface px-4 py-2 text-sm font-bold text-ink focus:not-sr-only focus:fixed focus:top-4 focus:left-4"
      >
        본문으로 건너뛰기
      </a>
      <div className="md:hidden">
        <AppHeader me={me.data} />
      </div>
      <div className="flex flex-1 flex-col md:min-h-0 md:flex-row md:overflow-hidden md:rounded-window md:bg-page">
        <Rail me={me.data} className="hidden md:flex" />
        <main
          id="main"
          tabIndex={-1}
          className={`@container relative min-w-0 flex-1 outline-none md:overflow-y-auto md:pb-0 ${
            groupId !== null ? 'pb-[calc(4rem+env(safe-area-inset-bottom))]' : ''
          }`}
        >
          <Outlet />
        </main>
      </div>
      {groupId !== null && <TabBar groupId={groupId} className="md:hidden" />}
    </div>
    </RailNavTopProvider>
  )
}
