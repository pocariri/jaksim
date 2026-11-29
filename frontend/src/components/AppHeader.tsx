// Figma v12/Header(74:682). 폰 폭(md 미만)의 공통 위쪽 줄. PC(md 이상)는 레일(Rail)을 쓴다.
// 높이 56px, 흰 바탕, 아래 1px 구분선(border/card), 좌우 16px. 왼쪽 가로형 로고(0.8배, 누르면 /groups),
// 오른쪽 표시 이름(14 Medium, 보조 글자)과 로그아웃(글자 버튼, 짙은 Bold).
// 표시 이름은 12자까지다. 360px 폭에서 한글 12자가 한 줄에 들어가지 않으면 자르지 않고 두 줄로 바꿔 쓴다.
import { Link } from 'react-router'
import type { Me } from '../api/types'
import { useLogout } from '../lib/useLogout'
import { Button } from './Button'
import { LogoHorizontal } from './Logo'

interface AppHeaderProps {
  me: Me
}

export function AppHeader({ me }: AppHeaderProps) {
  const logoutMutation = useLogout()

  return (
    <header className="flex h-14 items-center justify-between gap-4 border-b border-line bg-surface px-4">
      <Link to="/groups" aria-label="작심내기, 내 그룹으로" className="shrink-0 rounded-lg">
        <LogoHorizontal size="small" />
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
