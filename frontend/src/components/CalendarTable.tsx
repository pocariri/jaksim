// 현황판의 "인증 현황" 카드(Figma 12:1133, 12:3154의 인증 현황).
// 제목 + 사람 × 날짜 표(BoardRowHeader 6:110, BoardColumnHeader 6:118, BoardCell 6:100) + 범례(BoardLegend 8:198).
// - 표: 행 머리 176px, 칸 36px, 칸 간격 4px, 열 머리 44px, 행 높이 40px(design.md).
// - 칸 상태 일곱 가지는 design.md "칸 상태" 표대로 색과 기호를 함께 쓴다. MISSED이면서 오늘이면 "오늘 · 아직" 칸이다.
// - certificationId가 있는 칸은 button이고 오른쪽 위에 흰 점이 있다. 마우스를 올리거나 포커스하면 2px 짙은 테두리.
// - 카드보다 표가 넓으면 표 영역만 가로로 스크롤하고 행 머리(이름)는 왼쪽에 고정한다.
// - REJECTED 칸은 방장에게만 certificationId가 오므로 방장에게만 눌러서 반려한 사진을 다시 볼 수 있다.
// - 칸마다 data-cell-key(membershipId와 날짜)를 단다. 사진 창을 닫을 때 연 버튼이 사라졌으면 같은 칸을 찾는 데 쓴다.
import type { BoardDay, BoardRow, DateString, DateTimeString, DayStatus } from '../api/types'
import { CALENDAR_REGION_ID, cellKey, ROW_HEADER_WIDTH } from '../lib/boardLayout'
import { formatKoreanDate, formatWeekday } from '../lib/format'
import { RoleBadge } from './Badge'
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
  /** Board.today */
  today: DateString
  /** 사진이 있는 칸을 눌렀을 때. trigger는 창을 닫은 뒤 포커스를 돌려줄 칸 버튼이다. */
  onOpenPhoto: (target: PhotoTarget, trigger: HTMLButtonElement) => void
  /** 카드 폭 등 배치(기본: 폭 가득) */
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

const LOOK_CLASS: Record<CellLook, string> = {
  certified: 'bg-success text-ink-inverse',
  missed: 'bg-danger text-ink-inverse',
  today: 'border-2 border-accent bg-accent-soft text-accent',
  rejected: 'bg-warning text-ink-inverse',
  exempt: 'bg-exempt-soft text-exempt',
  notApplicable: 'bg-subtle text-ink-mute',
  future: 'border border-line-default bg-surface',
}

function LookSymbol({ look }: { look: CellLook }) {
  switch (look) {
    case 'certified':
      return <Icon name="check" size={16} />
    case 'missed':
      return <Icon name="x" size={16} />
    case 'today':
      return <Icon name="clock" size={16} />
    case 'rejected':
      return <span className="text-sm font-bold">!</span>
    case 'exempt':
      return <span className="text-xs font-bold">면</span>
    case 'notApplicable':
      return <span className="text-sm font-bold">–</span>
    case 'future':
      return null
  }
}

/** 칸의 겉모양. 표(36px)와 범례(24px)가 함께 쓴다. 꾸밈이라 화면 낭독기에는 숨긴다. */
function CellFace({ look, photo, small = false }: { look: CellLook; photo: boolean; small?: boolean }) {
  return (
    <span
      aria-hidden="true"
      className={`relative flex shrink-0 items-center justify-center rounded-md ${small ? 'size-6' : 'size-9'} ${LOOK_CLASS[look]}`}
    >
      <LookSymbol look={look} />
      {photo && (
        <span
          className={`absolute rounded-full bg-surface ${small ? 'top-0.5 right-0.5 size-1' : 'top-0.75 right-0.75 size-1.5'}`}
        />
      )}
    </span>
  )
}

// ---------- 표 ----------

export function CalendarTable({ dates, rows, today, onOpenPhoto, className = 'w-full' }: CalendarTableProps) {
  return (
    <section
      aria-labelledby="calendar-title"
      className={`flex min-w-0 flex-col gap-4 rounded-3xl bg-surface p-6 shadow-card ${className}`}
    >
      <div className="flex flex-col gap-1">
        <h2 id="calendar-title" className="text-lg font-bold text-ink">
          인증 현황
        </h2>
        <p className="text-sm text-ink-sub">
          {dates.includes(today) ? `사람 × 날짜. 오늘은 ${formatKoreanDate(today)}` : '사람 × 날짜'}
        </p>
      </div>

      {/* 표가 카드보다 넓으면 이 영역만 가로로 스크롤한다. 키보드로도 스크롤할 수 있게 포커스를 받는다. */}
      <div
        id={CALENDAR_REGION_ID}
        role="region"
        aria-labelledby="calendar-title"
        tabIndex={0}
        className="relative -m-2 overflow-x-auto p-1"
      >
        <table className="border-separate border-spacing-1">
          <caption className="sr-only">
            구성원별 날짜별 인증 상태. 흰 점이 있는 칸은 눌러서 사진을 볼 수 있어요.
          </caption>
          <thead>
            <tr>
              <td className={`${STICKY} p-0`} style={{ width: ROW_HEADER_WIDTH }} />
              {dates.map((date) => (
                <ColumnHeader key={date} date={date} isToday={date === today} />
              ))}
            </tr>
          </thead>
          <tbody>
            {rows.map((row) => (
              <CalendarRow
                key={row.membershipId}
                row={row}
                dates={dates}
                today={today}
                onOpenPhoto={onOpenPhoto}
              />
            ))}
          </tbody>
        </table>
      </div>

      <BoardLegend />
    </section>
  )
}

// 행 머리는 가로 스크롤해도 왼쪽에 남는다. 칸 사이 4px 틈으로 지나가는 칸이 비치지 않게 흰 그림자로 덮는다.
const STICKY =
  'sticky left-0 z-10 bg-surface shadow-[4px_0_0_0_var(--color-surface),-4px_0_0_0_var(--color-surface)]'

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
        <span aria-hidden="true" className={`text-xs font-medium ${isToday ? '' : 'text-ink-mute'}`}>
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
  dates,
  today,
  onOpenPhoto,
}: {
  row: BoardRow
  dates: DateString[]
  today: DateString
  onOpenPhoto: CalendarTableProps['onOpenPhoto']
}) {
  const dayByDate = new Map(row.days.map((day) => [day.date, day]))
  return (
    <tr>
      <th scope="row" className={`${STICKY} p-0 text-left font-medium`}>
        <span className="flex h-9 items-center gap-2 px-2" style={{ width: ROW_HEADER_WIDTH }}>
          <span className="min-w-0 flex-1 truncate text-sm font-medium text-ink" title={row.displayName}>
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
        className="group block cursor-pointer rounded-md"
      >
        <span className="relative block rounded-md">
          <CellFace look={look} photo />
          {/* Hover(와 포커스): 2px 짙은 테두리 */}
          <span
            aria-hidden="true"
            className="pointer-events-none absolute inset-0 rounded-md group-hover:ring-2 group-hover:ring-ink group-hover:ring-inset group-focus-visible:ring-2 group-focus-visible:ring-ink group-focus-visible:ring-inset"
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

const LEGEND: { look: CellLook; label: string; photo?: boolean }[] = [
  { look: 'certified', label: '인증', photo: true },
  { look: 'missed', label: '미인증 (벌금)' },
  { look: 'today', label: '오늘 · 아직' },
  { look: 'rejected', label: '반려' },
  { look: 'exempt', label: '면제' },
  { look: 'notApplicable', label: '대상 아님' },
  { look: 'future', label: '아직 오지 않은 날' },
]

/** Figma BoardLegend(8:198). 폭은 표를 따르고(카드 폭을 넓히지 않는다) 좁으면 줄을 바꾼다. */
function BoardLegend() {
  return (
    <div className="flex w-0 min-w-full flex-wrap items-center gap-x-4 gap-y-2">
      {LEGEND.map(({ look, label, photo = false }) => (
        <span key={look} className="flex items-center gap-2">
          <CellFace look={look} photo={photo} small />
          <span className="text-sm font-medium whitespace-nowrap text-ink-sub">{label}</span>
        </span>
      ))}
      <p className="text-sm font-medium text-ink">흰 점이 있는 칸은 눌러서 사진 보기</p>
    </div>
  )
}
