// Figma Badge(5:260). 색만으로 구분하지 않도록 글자(와 기호)를 항상 함께 쓴다.
// 지금은 그룹 목록에 쓰는 종류만 있다: 그룹 단계(phase) 4가지, 내 역할 2가지.
// 칸 상태(인증·미인증 등), 면제 신청(대기·승인·거절), 상한 도달, 취소(면제), 대상 아님은 그 화면을 만들 때 더한다.
import type { GroupPhase, Role } from '../api/types'
import { Icon } from './Icon'

const PHASE: Record<GroupPhase, { label: string; className: string }> = {
  UPCOMING: { label: '시작 전', className: 'bg-neutral text-ink-sub' },
  ACTIVE: { label: '진행 중', className: 'bg-accent-soft text-accent' },
  GRACE: { label: '정리 기간', className: 'bg-warning-soft text-warning' },
  CLOSED: { label: '종료', className: 'border border-line-default bg-subtle text-ink-mute' },
}

const BASE = 'inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-1 text-xs font-bold whitespace-nowrap'

/** 그룹 단계: 시작 전 / 진행 중 / 정리 기간 / 종료 */
export function PhaseBadge({ phase }: { phase: GroupPhase }) {
  const { label, className } = PHASE[phase]
  return <span className={`${BASE} ${className}`}>{label}</span>
}

/** 내 역할: 방장(왕관 기호) / 구성원 */
export function RoleBadge({ role }: { role: Role }) {
  if (role === 'OWNER') {
    return (
      <span className={`${BASE} bg-accent text-ink-inverse`}>
        <Icon name="crown" size={12} />
        방장
      </span>
    )
  }
  return <span className={`${BASE} bg-neutral text-ink-sub`}>구성원</span>
}
