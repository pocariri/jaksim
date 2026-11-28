// Figma Header(6:71). 로그인한 화면 공통 머리말.
// 폰(Mobile): 높이 56px, 좌우 16px, 로그아웃은 글자 버튼(Text/Small).
// PC(Desktop, md 이상): 높이 64px, 좌우 32px, 로그아웃은 보조 버튼(Secondary/Small).
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { Link, useNavigate } from 'react-router'
import { logout } from '../api/auth'
import type { Me } from '../api/types'
import { Button } from './Button'

interface AppHeaderProps {
  me: Me
}

export function AppHeader({ me }: AppHeaderProps) {
  const queryClient = useQueryClient()
  const navigate = useNavigate()

  const logoutMutation = useMutation({
    mutationFn: logout,
    // 성공(204)이든 이미 로그아웃된 401이든, 서버에 닿지 못했든 이 기기에서는 로그아웃한 것으로 보고
    // 저장해 둔 데이터를 모두 지운 뒤 로그인 화면으로 보낸다.
    onSettled: () => {
      queryClient.clear()
      navigate('/login', { replace: true })
    },
  })

  const logoutProps = {
    size: 'small' as const,
    loading: logoutMutation.isPending,
    onClick: () => logoutMutation.mutate(),
  }

  return (
    <header className="flex h-14 items-center justify-between gap-4 border-b border-line bg-surface px-4 md:h-16 md:px-8">
      <Link
        to="/groups"
        className="shrink-0 rounded-lg text-lg font-bold text-accent md:text-title"
      >
        작심내기
      </Link>
      <div className="flex min-w-0 items-center gap-1 md:gap-4">
        <p className="min-w-0 truncate text-sm font-medium text-ink-sub md:text-base">
          {me.displayName}
        </p>
        {/* 화면 크기에 따라 버튼 모양만 바뀐다. 숨긴 쪽은 display:none이라 키보드·낭독기에 잡히지 않는다. */}
        <span className="md:hidden">
          <Button variant="text" {...logoutProps}>
            로그아웃
          </Button>
        </span>
        <span className="hidden md:inline-flex">
          <Button variant="secondary" {...logoutProps}>
            로그아웃
          </Button>
        </span>
      </div>
    </header>
  )
}
