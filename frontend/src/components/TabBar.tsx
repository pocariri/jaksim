// Figma v12/TabBar(74:789). 폰 폭(md 미만)에서 그룹 안 화면(오늘 인증, 현황판)의 아래쪽 고정 탭 줄.
// 높이 64px(위 1px 테두리 포함), 흰 바탕, 위 테두리 border/card, 안쪽 8px. 탭 3개(현황판, 오늘 인증, 내 그룹)는 같은 폭,
// 아이콘 24px + 글자 12px. 지금 화면의 탭은 탭 영역 전체가 짙은 알약(neutral/dark) + 흰 아이콘·Bold 글자,
// 꺼진 탭은 text/secondary 아이콘·Medium 글자. aria-current="page"(NavLink가 단다)로도 알린다.
// 아이폰의 아래 안전 영역만큼 아래 여백을 더한다(index.html의 viewport-fit=cover). 본문은 RequireAuth가 그만큼 띄운다.
// 내 그룹 화면(/groups)에는 탭 줄이 없다(RequireAuth가 그룹 화면에서만 그린다).
import { NavLink } from 'react-router'
import { Icon } from './Icon'

export function TabBar({ groupId, className = '' }: { groupId: number; className?: string }) {
  return (
    <nav
      aria-label="주 메뉴"
      className={`fixed inset-x-0 bottom-0 z-40 border-t border-line bg-surface pb-[env(safe-area-inset-bottom)] ${className}`}
    >
      <ul className="flex h-[calc(4rem-1px)] p-2">
        <Tab to={`/g/${groupId}/board`} icon="grid" label="현황판" />
        <Tab to={`/g/${groupId}`} icon="camera" label="오늘 인증" />
        <Tab to="/groups" icon="users" label="내 그룹" />
      </ul>
    </nav>
  )
}

function Tab({ to, icon, label }: { to: string; icon: 'grid' | 'camera' | 'users'; label: string }) {
  return (
    <li className="flex min-w-0 flex-1">
      <NavLink
        to={to}
        end
        className={({ isActive }) =>
          `flex min-w-0 flex-1 flex-col items-center justify-center gap-1 rounded-full text-xs whitespace-nowrap ${
            isActive ? 'bg-ink font-bold text-ink-inverse' : 'font-medium text-ink-sub'
          }`
        }
      >
        <Icon name={icon} size={24} />
        {label}
      </NavLink>
    </li>
  )
}
