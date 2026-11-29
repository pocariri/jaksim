// 현황판의 "인증 현황" 카드(Figma V12 시안 69:7335, 칸은 v7/BoardCell 50:580).
// 제목 줄: 제목 "인증 현황"(18 Medium) + 범례(일곱 가지 칸 상태와 사진 점). 그 아래 사람 × 날짜 표, 줄 끝에 누적 벌금과 상한 알약.
// - 표 크기: 행 머리 96px(이니셜 동그라미 · 이름 · "방장" 글자) + 24px, 칸 24px, 칸 간격 6px, 열 머리 40px(오늘 열은 라임).
// - 칸 상태 일곱 가지는 바탕 + 기호(✓ ✕ 시계 ! 면 –)로 나타낸다. 색만으로 구분하지 않는다. MISSED이면서 오늘이면 "오늘 · 아직" 칸이다.
// - certificationId가 있는 칸은 button이고 오른쪽 위에 4px 점(text/muted)이 있다. 마우스를 올리거나 포커스하면 2px 짙은 테두리.
// - 사람이 많아도(20명) 모든 줄을 보여 주고 카드가 아래로 길어진다.
// - 카드보다 표가 넓으면 표 영역만 가로로 스크롤한다. 행 머리(이름)는 왼쪽에 고정하고, 본문이 넓으면 누적 벌금도 오른쪽에 고정한다.
// - REJECTED 칸은 방장에게만 certificationId가 오므로 방장에게만 눌러서 반려한 사진을 다시 볼 수 있다.
// - 칸마다 data-cell-key(membershipId와 날짜)를 단다. 사진 창을 닫을 때 연 버튼이 사라졌으면 같은 칸을 찾는 데 쓴다.
import type { CSSProperties } from 'react'
import type { BoardDay, BoardRow, DateString, DateTimeString, DayStatus, FineSummary } from '../api/types'
import {
  CALENDAR_REGION_ID,
  calendarTableMinWidth,
  cellKey,
  COLUMN_GAP_PADDING,
  ROW_HEADER_WIDTH,
  summaryWidth,
} from '../lib/boardLayout'
import { formatKoreanDate, formatWeekday, formatWon } from '../lib/format'
import { Avatar } from './Avatar'
import { CapReachedBadge } from './Badge'
import { BOARD_CARD } from './BoardStats'
import { Icon } from './Icon'

/** 사진 크게 보기를 열 때 넘기는 칸 정보 */
export interface PhotoTarget {
  certificationId: number
  membershipId: number
  displayName: string
  date: DateString
  status: Extract<DayStatus, 'CERTIFIED' | 'REJECTED'>
  /** 올린 시각(BoardDay.uploadedAt). 없으면 사진 창은 날짜만 보여 준다. */
  uploadedAt?: DateTimeString | null
}

interface CalendarTableProps {
  dates: DateString[]
  rows: BoardRow[]
  /** 줄 끝의 누적 벌금과 상한 도달(Board.fines) */
  fines: FineSummary[]
  /** Board.today */
  today: DateString
  /** 사진이 있는 칸을 눌렀을 때. trigger는 창을 닫은 뒤 포커스를 돌려줄 칸 버튼이다. */
  onOpenPhoto: (target: PhotoTarget, trigger: HTMLButtonElement) => void
  className?: string
}

// ---------- 칸 모양 ----------

/** BoardCell의 Status. MISSED는 날짜가 오늘이면 Today, 지난 날이면 Missed다. */
type CellLook = 'certified' | 'missed' | 'today' | 'rejected' | 'exempt' | 'notApplicable' | 'future'

function cellLook(status: DayStatus, isToday: boolean): CellLook {
  switch (status) {
    case 'CERTIFIED':
      return 'certified'
    case 'MISSED':
      return isToday ? 'today' : 'missed'
    case 'REJECTED':
      return 'rejected'
    case 'EXEMPT':
      return 'exempt'
    case 'NOT_APPLICABLE':
      return 'notApplicable'
    case 'FUTURE':
      return 'future'
  }
}

/** 화면 낭독기가 읽는 상태 이름(범례의 이름과 같은 뜻) */
const LOOK_LABEL: Record<CellLook, string> = {
  certified: '인증',
  missed: '미인증',
  today: '오늘 아직 인증 전',
  rejected: '반려',
  exempt: '면제',
  notApplicable: '대상 아님',
  future: '아직 오지 않은 날',
}

// Figma v7/BoardCell(V12 색): 인증 cell/done, 미인증 cell/missed, 반려 cell/rejected, 오늘(아직) 흰 바탕 + 회색 시계,
// 면제 흰 바탕 + text/muted "면", 대상 아님 바탕 없이 text/secondary "–", 오지 않은 날 cell/future.
const LOOK_CLASS: Record<CellLook, string> = {
  certified: 'bg-done-soft text-done',
  missed: 'bg-danger-soft text-danger',
  today: 'bg-surface text-done',
  rejected: 'bg-warning-soft text-warning',
  exempt: 'bg-surface text-ink-mute',
  notApplicable: 'text-ink-sub',
  future: 'bg-cell-future',
}

function LookSymbol({ look }: { look: CellLook }) {
  switch (look) {
    case 'certified':
      return <Icon name="cellCheck" size={14} />
    case 'missed':
      return <Icon name="cellX" size={14} />
    case 'today':
      return <Icon name="cellClock" size={14} />
    case 'rejected':
      return <span className="text-sm font-bold">!</span>
    case 'exempt':
      return <span className="text-xs font-bold">면</span>
    case 'notApplicable':
      return <span className="text-xs font-medium">–</span>
    case 'future':
      return null
  }
}

/** 칸의 겉모양(24px, 둥글기 8px). 꾸밈이라 화면 낭독기에는 숨긴다. 사진 점: 4px, 왼쪽 18px · 위 2px. */
function CellFace({ look, photo }: { look: CellLook; photo: boolean }) {
  return (
    <span
      aria-hidden="true"
      className={`relative flex size-6 shrink-0 items-center justify-center rounded-lg ${LOOK_CLASS[look]}`}
    >
      <LookSymbol look={look} />
      {photo && <span className="absolute top-0.5 left-4.5 size-1 rounded-full bg-ink-mute" />}
    </span>
  )
}

// ---------- 카드 ----------

export function CalendarTable({ dates, rows, fines, today, onOpenPhoto, className = '' }: CalendarTableProps) {
  const fineByMember = new Map(fines.map((fine) => [fine.membershipId, fine]))
  const summary = summaryWidth(fines.map((fine) => `${formatWon(fine.totalFine)}원`))

  return (
    <section aria-labelledby="calendar-title" className={`${BOARD_CARD} gap-4 bg-surface ${className}`}>
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <h2 id="calendar-title" className="mr-auto text-card-title font-medium text-ink">
          인증 현황
        </h2>
        <BoardLegend />
      </div>

      {/* 표가 카드보다 넓으면 이 영역만 가로로 스크롤한다. 키보드로도 스크롤할 수 있게 포커스를 받는다.
          Tab으로 칸을 옮겨 갈 때 포커스된 칸이 고정된 행 머리(와 넓을 때의 누적 벌금 열) 밑에 숨지 않게,
          그 폭만큼 scroll-padding을 둔다(표가 가장 작은 폭일 때 누적 벌금 열의 폭은 summary). */}
      <div
        id={CALENDAR_REGION_ID}
        role="region"
        aria-labelledby="calendar-title"
        tabIndex={0}
        className="relative -m-1.5 overflow-x-auto rounded-lg scroll-pr-0 @min-[640px]:scroll-pr-(--sticky-right)"
        style={
          {
            scrollPaddingLeft: ROW_HEADER_WIDTH + COLUMN_GAP_PADDING + 12,
            '--sticky-right': `${summary + 12}px`,
          } as CSSProperties
        }
      >
        <table
          className="w-full table-fixed border-separate border-spacing-1.5"
          style={{ minWidth: calendarTableMinWidth(dates.length, summary) }}
        >
          <caption className="sr-only">
            구성원별 날짜별 인증 상태와 누적 벌금. 점이 있는 칸은 눌러서 사진을 볼 수 있어요.
          </caption>
          <colgroup>
            <col style={{ width: ROW_HEADER_WIDTH + COLUMN_GAP_PADDING }} />
            {dates.map((date) => (
              <col key={date} style={{ width: 24 }} />
            ))}
            <col />
          </colgroup>
          <thead>
            <tr>
              <td className={`${STICKY_LEFT} p-0`} />
              {dates.map((date) => (
                <ColumnHeader key={date} date={date} isToday={date === today} />
              ))}
              <th
                scope="col"
                className={`${STICKY_RIGHT} p-0 pl-4.5 text-right align-bottom text-xs font-medium whitespace-nowrap text-ink-sub`}
              >
                누적 벌금
              </th>
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <CalendarRow
                key={row.membershipId}
                row={row}
                fine={fineByMember.get(row.membershipId)}
                dates={dates}
                today={today}
                onOpenPhoto={onOpenPhoto}
              />
            ))}
          </tbody>
        </table>
      </div>
    </section>
  )
}

// 행 머리는 가로 스크롤해도 왼쪽에 남는다. 칸 사이 6px 틈으로 지나가는 칸이 비치지 않게 흰 그림자로 덮는다.
const STICKY_LEFT =
  'sticky left-0 z-10 bg-surface shadow-[6px_0_0_0_var(--color-surface),-6px_0_0_0_var(--color-surface)]'
// 누적 벌금은 본문이 넓을 때(폰이 아닐 때)만 오른쪽에 남긴다. 폰에서는 칸이 들어갈 자리가 모자라서다.
const STICKY_RIGHT =
  '@min-[640px]:sticky @min-[640px]:right-0 @min-[640px]:z-10 bg-surface @min-[640px]:shadow-[-6px_0_0_0_var(--color-surface),6px_0_0_0_var(--color-surface)]'

function ColumnHeader({ date, isToday }: { date: DateString; isToday: boolean }) {
  const [, month, day] = date.split('-').map(Number)
  // 달이 바뀌는 날은 '12/1'처럼 달을 붙인다.
  const dayLabel = day === 1 ? `${month}/${day}` : String(day)
  return (
    <th scope="col" className="p-0 align-bottom font-normal">
      <span
        className={`flex h-10 w-6 flex-col items-center justify-center rounded-lg whitespace-nowrap ${
          isToday ? 'bg-lime text-ink' : ''
        }`}
      >
        <span aria-hidden="true" className={`text-xs ${isToday ? 'text-ink' : 'text-ink-sub'}`}>
          {isToday ? '오늘' : formatWeekday(date)}
        </span>
        <span aria-hidden="true" className={`text-sm text-ink ${isToday ? 'font-bold' : 'font-medium'}`}>
          {dayLabel}
        </span>
        <span className="sr-only">
          {formatKoreanDate(date)}
          {isToday && ' 오늘'}
        </span>
      </span>
    </th>
  )
}

function CalendarRow({
  row,
  fine,
  dates,
  today,
  onOpenPhoto,
}: {
  row: BoardRow
  fine: FineSummary | undefined
  dates: DateString[]
  today: DateString
  onOpenPhoto: CalendarTableProps['onOpenPhoto']
}) {
  const dayByDate = new Map(row.days.map((day) => [day.date, day]))
  return (
    <tr>
      <th scope="row" className={`${STICKY_LEFT} p-0 pr-4.5 text-left font-medium`}>
        <span className="flex min-h-6 items-center gap-2" style={{ width: ROW_HEADER_WIDTH }}>
          <Avatar name={row.displayName} />
          {/* 이름은 12자까지다. 행 머리 폭(96px, Figma 그대로) 안에서 두 줄까지 바꿔 쓰고, 넘치면 줄인다.
              전체 이름은 title과 화면 낭독기(글자 그대로)로 알린다. */}
          <span
            className="line-clamp-2 min-w-0 text-sm leading-[18px] font-medium [overflow-wrap:anywhere] text-ink"
            title={row.displayName}
          >
            {row.displayName}
          </span>
          {row.role === 'OWNER' && <span className="shrink-0 text-xs font-medium text-ink-sub">방장</span>}
        </span>
      </th>
      {dates.map((date) => (
        <td key={date} className="p-0" data-cell-key={cellKey(row.membershipId, date)}>
          <Cell row={row} date={date} day={dayByDate.get(date)} isToday={date === today} onOpenPhoto={onOpenPhoto} />
        </td>
      ))}
      <td className={`${STICKY_RIGHT} p-0 pl-4.5`}>
        {fine && (
          <span className="flex items-center justify-end gap-2 whitespace-nowrap">
            {fine.capReached && <CapReachedBadge pill />}
            <span className="text-sm font-medium text-ink">{formatWon(fine.totalFine)}원</span>
          </span>
        )}
      </td>
    </tr>
  )
}

function Cell({
  row,
  date,
  day,
  isToday,
  onOpenPhoto,
}: {
  row: BoardRow
  date: DateString
  day: BoardDay | undefined
  isToday: boolean
  onOpenPhoto: CalendarTableProps['onOpenPhoto']
}) {
  const where = `${row.displayName} ${formatKoreanDate(date)}`

  // 서버가 이 날짜의 칸을 내려 주지 않았으면 빈 칸으로 두고 그렇게 읽어 준다.
  if (!day) {
    return (
      <span className="block">
        <CellFace look="future" photo={false} />
        <span className="sr-only">{where} 기록 없음</span>
      </span>
    )
  }

  const look = cellLook(day.status, isToday)
  const label = `${where} ${LOOK_LABEL[look]}`
  const certificationId = day.certificationId ?? null
  const canOpen = certificationId !== null && (day.status === 'CERTIFIED' || day.status === 'REJECTED')

  if (canOpen) {
    const status = day.status as PhotoTarget['status']
    return (
      <button
        type="button"
        aria-label={`${label}, 사진 보기`}
        aria-haspopup="dialog"
        onClick={(event) =>
          onOpenPhoto(
            {
              certificationId,
              membershipId: row.membershipId,
              displayName: row.displayName,
              date,
              status,
              uploadedAt: day.uploadedAt ?? null,
            },
            event.currentTarget,
          )
        }
        className="group block cursor-pointer rounded-lg"
      >
        <span className="relative block rounded-lg">
          <CellFace look={look} photo />
          {/* Hover(와 포커스): 2px 짙은 테두리 */}
          <span
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 rounded-lg group-hover:ring-2 group-hover:ring-ink group-hover:ring-inset group-focus-visible:ring-2 group-focus-visible:ring-ink group-focus-visible:ring-inset"
          />
        </span>
      </button>
    )
  }

  return (
    <span className="block">
      <CellFace look={look} photo={false} />
      <span className="sr-only">{label}</span>
    </span>
  )
}

// ---------- 범례 ----------

const LEGEND: { look: CellLook; label: string }[] = [
  { look: 'certified', label: '인증' },
  { look: 'missed', label: '미인증' },
  { look: 'today', label: '오늘' },
  { look: 'rejected', label: '반려' },
  { look: 'exempt', label: '면제' },
  { look: 'notApplicable', label: '대상 아님' },
  { look: 'future', label: '오지 않은 날' },
]

/**
 * Figma Legend(69:7339): 18px 칸 + 이름(12 Medium 보조 글자), 항목 간격 16px. 칸은 표의 24px 칸을 그대로 줄인 모양이다.
 * 끝에 사진 점(5px, text/muted)과 뜻.
 */
function BoardLegend() {
  return (
    <ul aria-label="범례" className="flex flex-wrap items-center gap-x-4 gap-y-2">
      {LEGEND.map(({ look, label }) => (
        <li key={look} className="flex items-center gap-1">
          <span aria-hidden="true" className="block size-4.5 shrink-0 overflow-hidden">
            <span className="block origin-top-left scale-75">
              <CellFace look={look} photo={false} />
            </span>
          </span>
          <span className="text-xs font-medium whitespace-nowrap text-ink-sub">{label}</span>
        </li>
      ))}
      <li className="flex items-center gap-1">
        <span aria-hidden="true" className="flex shrink-0 items-center">
          <span className="size-1.25 rounded-full bg-ink-mute" />
        </span>
        <span className="text-xs font-medium whitespace-nowrap text-ink-sub">점: 눌러서 사진 보기</span>
      </li>
    </ul>
  )
}
