// Figma v2/Sidebar(16:393, 현황판 색 정리안 26:2553의 26:2555). PC(md 이상)의 왼쪽 사이드바. 폭 200px, 흰 바탕.
// 위에서부터: 로고, "지금 그룹" 상자, 메뉴(현황판 / 오늘 인증 / 내 그룹), 아래에 내 이름과 로그아웃.
// - 메뉴는 이미 있는 주소만 쓴다: /g/:groupId/board, /g/:groupId, /groups.
// - 그룹 화면(/g/:groupId…)이 아닐 때(/groups)는 "지금 그룹" 상자와 그룹에 딸린 메뉴(현황판, 오늘 인증)를 그리지 않는다.
//   그 상태의 디자인이 아직 없어 가장 단순한 쪽으로 정했다.
// - "지금 그룹" 상자는 그룹 정보(GET /api/groups/{id})를 받아야 보인다. 못 받으면(403·404 등) 상자만 빠진다.
// - 지금 화면의 메뉴는 aria-current="page"(NavLink가 단다), 왼쪽 파란 막대, 파란 아이콘, 굵은 글자로 표시한다.
import { useQuery } from '@tanstack/react-query'
import { Link, NavLink, useMatch } from 'react-router'
import { fetchGroup, groupDetailQueryKey } from '../api/groups'
import type { Me } from '../api/types'
import { useLogout } from '../lib/useLogout'
import { Avatar } from './Avatar'
import { Icon } from './Icon'
import { Spinner } from './Spinner'

/** 주소가 그룹 화면이면 그 그룹 번호. 아니면 null. */
function useCurrentGroupId(): number | null {
  const match = useMatch('/g/:groupId/*')
  const value = match?.params.groupId
  return value !== undefined && /^\d{1,15}$/.test(value) ? Number(value) : null
}

export function Sidebar({ me, className = '' }: { me: Me; className?: string }) {
  const groupId = useCurrentGroupId()
  const logoutMutation = useLogout()

  return (
    <div className={`w-50 shrink-0 flex-col gap-6 bg-surface px-4 pt-6 pb-4 ${className}`}>
      <Link to="/groups" className="self-start rounded-lg px-2 text-title font-bold text-accent">
        작심내기
      </Link>

      {groupId !== null && <CurrentGroup groupId={groupId} />}

      <nav aria-label="주 메뉴">
        <ul className="flex flex-col gap-1">
          {groupId !== null && (
            <>
              <NavItem to={`/g/${groupId}/board`} icon="grid" label="현황판" />
              <NavItem to={`/g/${groupId}`} icon="camera" label="오늘 인증" />
            </>
          )}
          <NavItem to="/groups" icon="users" label="내 그룹" />
        </ul>
      </nav>

      <div className="mt-auto flex flex-col gap-3 border-t border-line pt-4">
        <p className="flex min-w-0 items-center gap-2 pl-2">
          <Avatar name={me.displayName} />
          <span className="min-w-0 truncate text-sm font-medium text-ink" title={me.displayName}>
            {me.displayName}
          </span>
        </p>
        <button
          type="button"
          aria-busy={logoutMutation.isPending || undefined}
          onClick={() => {
            if (!logoutMutation.isPending) logoutMutation.mutate()
          }}
          className="flex cursor-pointer items-center gap-3 self-start rounded-lg p-2 text-sm font-medium text-ink-sub hover:bg-panel"
        >
          {logoutMutation.isPending ? <Spinner size={20} /> : <Icon name="logout" size={20} />}
          {logoutMutation.isPending ? '로그아웃하는 중' : '로그아웃'}
        </button>
      </div>
    </div>
  )
}

/** "지금 그룹" 상자: 목표, 구성원 수와 내 역할 */
function CurrentGroup({ groupId }: { groupId: number }) {
  const group = useQuery({
    queryKey: groupDetailQueryKey(groupId),
    queryFn: ({ signal }) => fetchGroup(groupId, signal),
  })
  if (!group.data) return null
  const { goal, memberCount, myRole } = group.data
  return (
    <section aria-labelledby="current-group-label" className="flex flex-col gap-2">
      <h2 id="current-group-label" className="px-2 text-xs font-medium text-ink-sub">
        지금 그룹
      </h2>
      <div className="flex flex-col gap-1 rounded-lg bg-panel p-3 break-words">
        <p className="text-sm font-bold text-ink">{goal}</p>
        <p className="text-xs text-ink-sub">
          구성원 {memberCount}명 · {myRole === 'OWNER' ? '방장' : '구성원'}
        </p>
      </div>
    </section>
  )
}

function NavItem({ to, icon, label }: { to: string; icon: 'grid' | 'camera' | 'users'; label: string }) {
  return (
    <li>
      <NavLink
        to={to}
        end
        className={({ isActive }) =>
          `relative flex h-10 items-center gap-3 rounded-lg pr-3 pl-4 text-sm hover:bg-panel ${
            isActive ? 'font-bold text-ink' : 'font-medium text-ink-sub'
          }`
        }
      >
        {({ isActive }) => (
          <>
            {isActive && (
              <span aria-hidden="true" className="absolute top-2.5 left-0 h-5 w-0.75 rounded-xs bg-accent" />
            )}
            <Icon name={icon} size={20} className={isActive ? 'text-accent' : ''} />
            {label}
          </>
        )}
      </NavLink>
    </li>
  )
}
