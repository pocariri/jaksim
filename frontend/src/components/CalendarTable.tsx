// 현황판의 "인증 현황" 카드(Figma 26:2665 Board card, 칸은 v2/BoardCell 21:304).
// 제목 줄: 제목 "인증 현황" + 범례(일곱 가지 칸 상태와 사진 점). 그 아래 사람 × 날짜 표, 줄 끝에 누적 벌금과 상한 도달 배지.
// - 표 크기: 행 머리 136px(이니셜 동그라미 · 이름 · 방장 배지) + 12px, 칸 36px, 칸 간격 2px, 열 머리 44px.
// - 칸 상태 일곱 가지는 연한 바탕 + 기호(✓ ✕ 시계 ! 면 –)로 나타낸다. 색만으로 구분하지 않는다. MISSED이면서 오늘이면 "오늘 · 아직" 칸이다.
// - certificationId가 있는 칸은 button이고 오른쪽 위에 점이 있다. 마우스를 올리거나 포커스하면 2px 짙은 테두리.
// - 카드보다 표가 넓으면 표 영역만 가로로 스크롤한다. 행 머리(이름)는 왼쪽에 고정하고, 본문이 넓으면 누적 벌금도 오른쪽에 고정한다.
// - REJECTED 칸은 방장에게만 certificationId가 오므로 방장에게만 눌러서 반려한 사진을 다시 볼 수 있다.
// - 칸마다 data-cell-key(membershipId와 날짜)를 단다. 사진 창을 닫을 때 연 버튼이 사라졌으면 같은 칸을 찾는 데 쓴다.
import type { CSSProperties } from 'react'
import type { BoardDay, BoardRow, DateString, DateTimeString, DayStatus, FineSummary } from '../api/types'
import {
  CALENDAR_REGION_ID,
  calendarTableMinWidth,
  cellKey,
  ROW_HEADER_PADDING,
  ROW_HEADER_WIDTH,
  summaryWidth,
} from '../lib/boardLayout'
import { formatKoreanDate, formatWeekday, formatWon } from '../lib/format'
import { Avatar } from './Avatar'
import { CapReachedBadge, RoleBadge } from './Badge'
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

// Figma 색 정리안: 바탕은 status/*-bg, 기호는 status/*-icon. "면"과 "–"는 글자라서 대비가 충분한 글자 색을 쓴다.
const LOOK_CLASS: Record<CellLook, string> = {
  certified: 'bg-success-soft text-success-icon',
  missed: 'bg-danger-soft text-danger-icon',
  today: 'border-2 border-accent bg-accent-soft text-accent',
  rejected: 'bg-warning-soft text-warning-icon',
  exempt: 'bg-exempt-soft text-exempt',
  notApplicable: 'bg-subtle text-ink-sub',
  future: 'bg-cell-future',
}

/** 사진 점의 색: 그 칸 기호의 색 */
const DOT_CLASS: Partial<Record<CellLook, string>> = {
  certified: 'bg-success-icon',
  rejected: 'bg-warning-icon',
}

function LookSymbol({ look }: { look: CellLook }) {
  switch (look) {
    case 'certified':
      return <Icon name="cellCheck" size={16} />
    case 'missed':
      return <Icon name="cellX" size={16} />
    case 'today':
      return <Icon name="cellClock" size={16} />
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

/** 칸의 겉모양(36px, 둥글기 8px). 꾸밈이라 화면 낭독기에는 숨긴다. */
function CellFace({ look, photo }: { look: CellLook; photo: boolean }) {
  return (
    <span
      aria-hidden="true"
      className={`relative flex size-9 shrink-0 items-center justify-center rounded-lg ${LOOK_CLASS[look]}`}
    >
      <LookSymbol look={look} />
      {photo && <span className={`absolute top-0.75 right-0.75 size-1.5 rounded-full ${DOT_CLASS[look] ?? 'bg-ink'}`} />}
    </span>
  )
}

// ---------- 카드 ----------

export function CalendarTable({ dates, rows, fines, today, onOpenPhoto }: CalendarTableProps) {
  const fineByMember = new Map(fines.map((fine) => [fine.membershipId, fine]))
  const summary = summaryWidth(fines.map((fine) => `${formatWon(fine.totalFine)}원`))

  return (
    <section
      aria-labelledby="calendar-title"
      className="flex min-w-0 flex-col gap-3 rounded-2xl border border-line bg-surface p-5"
    >
      <div className="flex flex-wrap items-center gap-x-4 gap-y-2">
        <h2 id="calendar-title" className="mr-auto text-lg font-bold text-ink">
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
        className="relative -m-0.5 overflow-x-auto rounded-lg scroll-pr-0 @min-[640px]:scroll-pr-(--sticky-right)"
        style={
          {
            scrollPaddingLeft: ROW_HEADER_WIDTH + ROW_HEADER_PADDING + 4,
            '--sticky-right': `${summary + 4}px`,
          } as CSSProperties
        }
      >
        <table
          className="w-full table-fixed border-separate border-spacing-0.5"
          style={{ minWidth: calendarTableMinWidth(dates.length, summary) }}
        >
          <caption className="sr-only">
            구성원별 날짜별 인증 상태와 누적 벌금. 점이 있는 칸은 눌러서 사진을 볼 수 있어요.
          </caption>
          <colgroup>
            <col style={{ width: ROW_HEADER_WIDTH + ROW_HEADER_PADDING }} />
            {dates.map((date) => (
              <col key={date} style={{ width: 36 }} />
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
                className={`${STICKY_RIGHT} p-0 pl-2.5 text-right align-bottom text-xs font-medium whitespace-nowrap text-ink-sub`}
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

// 행 머리는 가로 스크롤해도 왼쪽에 남는다. 칸 사이 2px 틈으로 지나가는 칸이 비치지 않게 흰 그림자로 덮는다.
const STICKY_LEFT =
  'sticky left-0 z-10 bg-surface shadow-[2px_0_0_0_var(--color-surface),-2px_0_0_0_var(--color-surface)]'
// 누적 벌금은 본문이 넓을 때(폰이 아닐 때)만 오른쪽에 남긴다. 폰에서는 칸이 들어갈 자리가 모자라서다.
const STICKY_RIGHT =
  '@min-[640px]:sticky @min-[640px]:right-0 @min-[640px]:z-10 bg-surface @min-[640px]:shadow-[-2px_0_0_0_var(--color-surface),2px_0_0_0_var(--color-surface)]'

function ColumnHeader({ date, isToday }: { date: DateString; isToday: boolean }) {
  const [, month, day] = date.split('-').map(Number)
  // 달이 바뀌는 날은 '12/1'처럼 달을 붙인다.
  const dayLabel = day === 1 ? `${month}/${day}` : String(day)
  return (
    <th scope="col" className="p-0 align-bottom font-normal">
      <span
        className={`flex h-11 w-9 flex-col items-center justify-center rounded-lg whitespace-nowrap ${
          isToday ? 'bg-accent text-ink-inverse' : ''
        }`}
      >
        <span aria-hidden="true" className={`text-xs font-medium ${isToday ? '' : 'text-ink-sub'}`}>
          {isToday ? '오늘' : formatWeekday(date)}
        </span>
        <span aria-hidden="true" className={`text-sm font-bold ${isToday ? '' : 'text-ink'}`}>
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
      <th scope="row" className={`${STICKY_LEFT} p-0 pr-2.5 text-left font-medium`}>
        <span className="flex h-9 items-center gap-2" style={{ width: ROW_HEADER_WIDTH }}>
          <Avatar name={row.displayName} />
          {/* 이름은 12자까지다. 행 머리 폭(136px) 안에서 두 줄까지 바꿔 쓴다(구성원은 한글 12자가 두 줄에 다 들어간다).
              방장 배지와 함께라 두 줄에도 넘치면 줄이고, 전체 이름은 title과 화면 낭독기(글자 그대로)로 알린다. */}
          <span
            className="line-clamp-2 min-w-0 text-sm leading-[18px] font-medium [overflow-wrap:anywhere] text-ink"
            title={row.displayName}
          >
            {row.displayName}
          </span>
          {row.role === 'OWNER' && <RoleBadge role="OWNER" />}
        </span>
      </th>
      {dates.map((date) => (
        <td key={date} className="p-0" data-cell-key={cellKey(row.membershipId, date)}>
          <Cell row={row} date={date} day={dayByDate.get(date)} isToday={date === today} onOpenPhoto={onOpenPhoto} />
        </td>
      ))}
      <td className={`${STICKY_RIGHT} p-0 pl-2.5`}>
        {fine && (
          <span className="flex items-center justify-end gap-2 whitespace-nowrap">
            {fine.capReached && <CapReachedBadge />}
            <span className="text-sm font-bold text-ink">{formatWon(fine.totalFine)}원</span>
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
 * Figma Legend(26:2669): 20px 칸 + 이름. 칸은 표의 36px 칸을 그대로 줄인 모양이다(기호·테두리 비율이 같다).
 * 끝에 사진 점의 뜻을 덧붙인다(예전 범례의 "흰 점이 있는 칸은 눌러서 사진 보기"를 옮긴 것. Figma에는 없다).
 */
function BoardLegend() {
  return (
    <ul aria-label="범례" className="flex flex-wrap items-center gap-x-3 gap-y-2">
      {LEGEND.map(({ look, label }) => (
        <li key={look} className="flex items-center gap-1">
          <span aria-hidden="true" className="block size-5 shrink-0 overflow-hidden">
            <span className="block origin-top-left scale-[0.5556]">
              <CellFace look={look} photo={false} />
            </span>
          </span>
          <span className="text-xs font-medium whitespace-nowrap text-ink-sub">{label}</span>
        </li>
      ))}
      <li className="flex items-center gap-1">
        <span aria-hidden="true" className="flex size-5 shrink-0 items-start justify-end p-0.5">
          <span className="size-1.5 rounded-full bg-success-icon" />
        </span>
        <span className="text-xs font-medium whitespace-nowrap text-ink-sub">점: 눌러서 사진 보기</span>
      </li>
    </ul>
  )
}
