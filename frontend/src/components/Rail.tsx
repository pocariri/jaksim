// Figma v12/Rail(69:7279). PC(md 이상) 창 왼쪽의 72px 레일. 예전 흰 사이드바(Sidebar)를 대신한다.
// 위에서부터: 로고 심볼(누르면 /groups), 메뉴 원형 버튼(현황판 / 오늘 인증 / 내 그룹), 맨 아래 로그아웃.
// - 버튼은 40px 원(v8/RailButton). 켜진 버튼(지금 화면)은 neutral/dark 면 + 흰 아이콘, 꺼진 버튼은 흰 면 + border/card 테두리.
// - 글자 라벨이 없으므로 aria-label로 이름을 주고, 지금 화면은 aria-current="page"(NavLink가 단다)로도 알린다.
//   마우스를 올리면 같은 이름이 title로 보인다. 포커스는 전역 :focus-visible(2px 짙은 선)로 보인다.
// - 메뉴 묶음의 시작 높이는 기본 268px(위 여백 20 + 로고 40 + 간격 208). 현황판은 첫 카드 윗변에 맞춘다(lib/railNavTop).
// - 그룹 화면(/g/:groupId…)이 아닐 때(/groups)는 그룹에 딸린 메뉴(현황판, 오늘 인증)를 그리지 않는다(예전 사이드바와 같은 규칙).
// - 예전 사이드바에 있던 "지금 그룹" 상자와 내 이름은 레일에 자리가 없다. 내 이름은 로그아웃 버튼의 이름과 title에 넣었다.
import { Link, NavLink } from 'react-router'
import type { Me } from '../api/types'
import { useCurrentGroupId } from '../lib/useCurrentGroupId'
import { useLogout } from '../lib/useLogout'
import { useRailNavTop } from '../lib/railNavTop'
import { Icon } from './Icon'
import { LogoSymbol } from './Logo'
import { Spinner } from './Spinner'

/** 레일 위 여백(20) + 로고(40) */
const NAV_ORIGIN = 60

const ROUND = 'flex size-10 shrink-0 items-center justify-center rounded-full'
const OFF = `${ROUND} border border-line bg-surface text-ink`
const ON = `${ROUND} bg-ink text-ink-inverse`

export function Rail({ me, className = '' }: { me: Me; className?: string }) {
  const groupId = useCurrentGroupId()
  const logoutMutation = useLogout()
  const navTop = useRailNavTop()

  return (
    // 틀이 화면 높이에 고정되므로, 화면이 낮으면 아래쪽 로그아웃이 잘리지 않게 레일만 스크롤한다.
    <div className={`w-18 shrink-0 flex-col items-center overflow-y-auto pt-5 pb-6 ${className}`}>
      <Link to="/groups" aria-label="작심내기, 내 그룹으로" title="내 그룹" className="shrink-0 rounded-full">
        <LogoSymbol size={40} />
      </Link>

      <nav aria-label="주 메뉴" style={{ marginTop: Math.max(16, navTop - NAV_ORIGIN) }}>
        <ul className="flex flex-col items-center gap-4">
          {groupId !== null && (
            <>
              <RailItem to={`/g/${groupId}/board`} icon="grid" label="현황판" />
              <RailItem to={`/g/${groupId}`} icon="camera" label="오늘 인증" />
            </>
          )}
          <RailItem to="/groups" icon="users" label="내 그룹" />
        </ul>
      </nav>

      <div className="mt-auto flex flex-col items-center gap-4 pt-4">
        <button
          type="button"
          aria-label={logoutMutation.isPending ? '로그아웃하는 중' : `로그아웃 (${me.displayName})`}
          title={`로그아웃 (${me.displayName})`}
          aria-busy={logoutMutation.isPending || undefined}
          onClick={() => {
            if (!logoutMutation.isPending) logoutMutation.mutate()
          }}
          className={`${OFF} cursor-pointer`}
        >
          {logoutMutation.isPending ? <Spinner size={20} /> : <Icon name="logout" size={20} />}
        </button>
      </div>
    </div>
  )
}

function RailItem({ to, icon, label }: { to: string; icon: 'grid' | 'camera' | 'users'; label: string }) {
  return (
    <li>
      <NavLink to={to} end aria-label={label} title={label} className={({ isActive }) => (isActive ? ON : OFF)}>
        <Icon name={icon} size={20} />
      </NavLink>
    </li>
  )
}
