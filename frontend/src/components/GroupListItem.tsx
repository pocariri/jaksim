// Figma v3/GroupListItem(30:562)을 V12로(75:7582). 카드 전체가 그 그룹의 폰 화면(/g/:groupId)으로 가는 링크다.
// 진행 단계 배지 + 내 역할 배지, 목표(18 Medium), 기간(startDate ~ endDate), 인원(memberCount)(14 Regular 보조 글자).
// 카드: 흰 바탕, 테두리·그림자 없음, 둥글기 28px, 안쪽 폰 20px · PC 28px, 항목 간격 12px.
import { Link } from 'react-router'
import type { GroupSummary } from '../api/types'
import { formatPeriod } from '../lib/format'
import { PhaseBadge, RoleBadge } from './Badge'
import { Icon } from './Icon'

export function GroupListItem({ group }: { group: GroupSummary }) {
  return (
    <Link
      to={`/g/${group.id}`}
      className="flex w-full flex-col gap-3 rounded-card bg-surface p-5 md:p-7"
    >
      <span className="flex items-center gap-2">
        <PhaseBadge phase={group.phase} />
        <RoleBadge role={group.myRole} />
      </span>
      <span className="text-card-title font-medium break-words text-ink">{group.goal}</span>
      <span className="flex items-center gap-3 text-sm text-ink-sub">
        <span className="flex shrink-0 items-center gap-1 whitespace-nowrap">
          <Icon name="calendar" size={16} />
          <span className="sr-only">기간</span>
          {formatPeriod(group.startDate, group.endDate)}
        </span>
        <span className="flex min-w-0 flex-1 items-center gap-1 whitespace-nowrap">
          <Icon name="users" size={16} />
          <span className="sr-only">인원</span>
          {group.memberCount}명
        </span>
        <Icon name="chevronRight" size={20} className="text-ink-sub" />
      </span>
    </Link>
  )
}
