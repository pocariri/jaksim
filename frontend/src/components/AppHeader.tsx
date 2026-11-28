// Figma Header(6:71). 폰 폭(md 미만)의 공통 머리말. PC(md 이상)는 사이드바(Sidebar)를 쓴다.
// 높이 56px, 좌우 16px, 로그아웃은 글자 버튼(Text/Small). 폰 틀의 새 디자인은 아직 없어 예전 모양을 둔다.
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
        <p className="min-w-0 truncate text-sm font-medium text-ink-sub">{me.displayName}</p>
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
