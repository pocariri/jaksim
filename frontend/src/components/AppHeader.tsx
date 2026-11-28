// Figma v3/Header(30:720) Device=Mobile. 폰 폭(md 미만)의 공통 머리말. PC(md 이상)는 사이드바(Sidebar)를 쓴다.
// 높이 56px, 흰 바탕, 아래 1px 구분선, 좌우 16px. 왼쪽 "작심내기"(누르면 /groups), 오른쪽 표시 이름과 로그아웃(Text/Small).
// 표시 이름은 12자까지다. 360px 폭에서 한글 12자가 한 줄에 들어가지 않으면 자르지 않고 두 줄로 바꿔 쓴다.
import { Link } from 'react-router'
import type { Me } from '../api/types'
import { useLogout } from '../lib/useLogout'
import { Button } from './Button'

interface AppHeaderProps {
  me: Me
}

export function AppHeader({ me }: AppHeaderProps) {
  const logoutMutation = useLogout()

  return (
    <header className="flex h-14 items-center justify-between gap-4 border-b border-line bg-surface px-4">
      <Link to="/groups" className="shrink-0 rounded-lg text-lg font-bold text-accent">
        작심내기
      </Link>
      <div className="flex min-w-0 items-center gap-1">
        <p className="line-clamp-2 min-w-0 text-right text-sm font-medium [overflow-wrap:anywhere] text-ink-sub">
          {me.displayName}
        </p>
        <Button
          variant="text"
          size="small"
          loading={logoutMutation.isPending}
          onClick={() => logoutMutation.mutate()}
        >
          로그아웃
        </Button>
      </div>
    </header>
  )
}
