// Figma Badge(5:260). 색만으로 구분하지 않도록 글자(와 기호)를 항상 함께 쓴다.
// 있는 종류: 그룹 단계(phase) 4가지, 내 역할 2가지, 칸 상태 5가지(인증·미인증·반려·면제·대상 아님).
// 벌금: 상한 도달, 취소(면제). 면제 신청: 대기(시계 기호)·승인·거절.
import type { DayStatus, ExemptionStatus, GroupPhase, Role } from '../api/types'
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

/** Figma에 배지가 있는 칸 상태. FUTURE(아직 오지 않은 날)는 배지 종류가 없다. */
export type BadgeDayStatus = Exclude<DayStatus, 'FUTURE'>

const DAY_STATUS: Record<BadgeDayStatus, { label: string; className: string; icon?: 'check' | 'x' | 'alert' }> = {
  CERTIFIED: { label: '인증', className: 'bg-success-soft text-success', icon: 'check' },
  MISSED: { label: '미인증', className: 'bg-danger-soft text-danger', icon: 'x' },
  REJECTED: { label: '반려', className: 'bg-warning-soft text-warning', icon: 'alert' },
  EXEMPT: { label: '면제', className: 'bg-exempt-soft text-exempt' },
  NOT_APPLICABLE: { label: '대상 아님', className: 'border border-line-default bg-subtle text-ink-mute' },
}

/** 칸 상태: 인증(✓) / 미인증(✕) / 반려(!) / 면제 / 대상 아님 */
export function DayStatusBadge({ status }: { status: BadgeDayStatus }) {
  const { label, className, icon } = DAY_STATUS[status]
  return (
    <span className={`${BASE} ${className}`}>
      {icon && <Icon name={icon} size={12} />}
      {label}
    </span>
  )
}

/** 벌금: 상한 도달(FineSummary.capReached). 흰 바탕 + 빨강 테두리와 글자 */
export function CapReachedBadge() {
  return <span className={`${BASE} border border-danger bg-surface text-danger`}>상한 도달</span>
}

/** 벌금: 취소(면제)(LedgerEntry.cancelled) */
export function CancelledBadge() {
  return <span className={`${BASE} bg-exempt-soft text-exempt`}>취소(면제)</span>
}

const EXEMPTION_STATUS: Record<ExemptionStatus, { label: string; className: string; icon?: 'clock' }> = {
  PENDING: { label: '대기', className: 'bg-accent-soft text-accent', icon: 'clock' },
  APPROVED: { label: '승인', className: 'bg-success-soft text-success' },
  REJECTED: { label: '거절', className: 'bg-danger-soft text-danger' },
}

/** 면제 신청 상태(Exemption.status): 대기(시계) / 승인 / 거절. 면제는 "반려"가 아니라 "거절"이라고 쓴다. */
export function ExemptionStatusBadge({ status }: { status: ExemptionStatus }) {
  const { label, className, icon } = EXEMPTION_STATUS[status]
  return (
    <span className={`${BASE} ${className}`}>
      {icon && <Icon name={icon} size={12} />}
      {label}
    </span>
  )
}
