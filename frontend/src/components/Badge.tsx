// Figma v3/Badge(30:254)를 V12 색으로(Screens v4 시안의 쓰임새에서 읽음). 색만으로 구분하지 않도록 글자(와 기호)를 항상 함께 쓴다.
// 있는 종류: 그룹 단계(phase) 4가지, 내 역할 2가지, 칸 상태 5가지(인증·미인증·반려·면제·대상 아님).
// 벌금: 상한 도달, 취소(면제). 면제 신청: 대기(시계 기호)·승인·거절.
// 모양: 연한 바탕 + 짙은 글씨, 안쪽 8px/4px, 12 Bold(테두리, 진한 채움 없음).
// - 세이지(accent/subtle) + 짙은 글자: 진행 중, 방장, 승인
// - neutral/bar + #545454: 시작 전, 구성원
// - cell/done-bg + #545454: 인증(✓), 정리 기간, 종료, 면제, 대상 아님, 취소(면제), 대기(시계), 거절
// - cell/missed: 미인증(✕), 상한 도달 / cell/rejected: 반려(!)
// 시안에 없는 것(정리 기간, 면제·대상 아님 배지, 취소(면제), 거절)은 가장 가까운 회색 배지(종료·대기)와 같게 했다.
import type { DayStatus, ExemptionStatus, GroupPhase, Role } from '../api/types'
import { Icon } from './Icon'

const PHASE: Record<GroupPhase, { label: string; className: string }> = {
  UPCOMING: { label: '시작 전', className: 'bg-neutral text-ink-on-subtle' },
  ACTIVE: { label: '진행 중', className: 'bg-sage text-ink' },
  GRACE: { label: '정리 기간', className: 'bg-done-soft text-done' },
  CLOSED: { label: '종료', className: 'bg-done-soft text-done' },
}

const BASE = 'inline-flex shrink-0 items-center gap-1 rounded-full px-2 py-1 text-xs font-bold whitespace-nowrap'
/** 현황판 제목 옆의 큰 배지(Figma Phase: 높이 28px, 안쪽 12px) */
const LARGE = 'inline-flex h-7 shrink-0 items-center gap-1 rounded-full px-3 text-xs font-bold whitespace-nowrap'

/** 그룹 단계: 시작 전 / 진행 중 / 정리 기간 / 종료 */
export function PhaseBadge({ phase, large = false }: { phase: GroupPhase; large?: boolean }) {
  const { label, className } = PHASE[phase]
  return <span className={`${large ? LARGE : BASE} ${className}`}>{label}</span>
}

/** 내 역할: 방장(왕관 기호) / 구성원 */
export function RoleBadge({ role, large = false }: { role: Role; large?: boolean }) {
  const base = large ? LARGE : BASE
  if (role === 'OWNER') {
    return (
      <span className={`${base} bg-sage text-ink`}>
        <Icon name="crown" size={12} />
        방장
      </span>
    )
  }
  return <span className={`${base} bg-neutral text-ink-on-subtle`}>구성원</span>
}

/** Figma에 배지가 있는 칸 상태. FUTURE(아직 오지 않은 날)는 배지 종류가 없다. */
export type BadgeDayStatus = Exclude<DayStatus, 'FUTURE'>

const DAY_STATUS: Record<BadgeDayStatus, { label: string; className: string; icon?: 'check' | 'x' | 'alert' }> = {
  CERTIFIED: { label: '인증', className: 'bg-done-soft text-done', icon: 'check' },
  MISSED: { label: '미인증', className: 'bg-danger-soft text-danger', icon: 'x' },
  REJECTED: { label: '반려', className: 'bg-warning-soft text-warning', icon: 'alert' },
  EXEMPT: { label: '면제', className: 'bg-done-soft text-done' },
  NOT_APPLICABLE: { label: '대상 아님', className: 'bg-done-soft text-done' },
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

/**
 * 벌금: 상한 도달(FineSummary.capReached). cell/missed 바탕 + 글자.
 * pill: 현황판 표·순위 줄의 알약(Figma Cap pill: 높이 20px, 안쪽 8px). 칸이 좁아 Figma대로 "상한"만 보이고,
 * 화면 낭독기는 예전과 같이 "상한 도달"로 읽는다(정해 주셔야 할 것: 보이는 문구).
 */
export function CapReachedBadge({ pill = false }: { pill?: boolean }) {
  return pill ? (
    <span className="inline-flex h-5 shrink-0 items-center rounded-full bg-danger-soft px-2 text-xs font-bold whitespace-nowrap text-danger">
      <span aria-hidden="true">상한</span>
      <span className="sr-only">상한 도달</span>
    </span>
  ) : (
    <span className={`${BASE} bg-danger-soft text-danger`}>상한 도달</span>
  )
}

/** 벌금: 취소(면제)(LedgerEntry.cancelled) */
export function CancelledBadge() {
  return <span className={`${BASE} bg-done-soft text-done`}>취소(면제)</span>
}

const EXEMPTION_STATUS: Record<ExemptionStatus, { label: string; className: string; icon?: 'clock' }> = {
  PENDING: { label: '대기', className: 'bg-done-soft text-done', icon: 'clock' },
  APPROVED: { label: '승인', className: 'bg-sage text-ink' },
  REJECTED: { label: '거절', className: 'bg-done-soft text-ink' },
}

/**
 * 면제 신청 상태(Exemption.status): 대기(회색 + 시계) / 승인(세이지 + 짙은 글자) / 거절(회색 + 짙은 글자).
 * 면제는 "반려"가 아니라 "거절"이라고 쓴다.
 */
export function ExemptionStatusBadge({ status }: { status: ExemptionStatus }) {
  const { label, className, icon } = EXEMPTION_STATUS[status]
  return (
    <span className={`${BASE} ${className}`}>
      {icon && <Icon name={icon} size={12} />}
      {label}
    </span>
  )
}
