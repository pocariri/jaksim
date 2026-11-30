// 현황판의 요약 카드 4장(Figma 현황판 V12 시안 69:7305의 벤토 카드).
// - TodayCard(69:7682): 세이지 카드. 오늘 인증한 사람 수 / 오늘 대상, "미인증 n명" 알약, 사람별 동그라미(5명씩 줄바꿈).
// - FundCard(69:7584): 모인 기금 큰 숫자, 날짜별 정산 막대 차트(가장 최근 정산일 강조 + 꼬리표), 사유별 건수 칩.
// - ProgressCard(69:7635): n / 전체 일, 하루 한 칸 눈금, 기간.
// - CapCard(69:7667): 상한에 닿은 사람 수 / 전체, 닿은 사람 알약, 상한 금액.
// 숫자와 차트는 모두 Board 응답에서 계산한다(lib/boardStats.ts). 계산식은 각 카드 위에 적었다.
// 차트가 숫자를 되풀이할 뿐이면 화면 낭독기에는 숨기고, 숫자에 없는 내용(날짜별 정산 금액)은 글로 따로 읽어 준다.
// 카드 공통: 흰 바탕(오늘 인증은 accent/subtle), 테두리 없음, 둥글기 28px, 안쪽 PC 28px·폰 20px.
// 제목 18 Medium, 큰 숫자 Light(56 또는 44), 단위 Regular 보조 글자.
import type { ReactNode } from 'react'
import type { Board, DayStatus } from '../api/types'
import {
  activeLedgerCount,
  dailyFineTotals,
  latestSettledDate,
  ledgerReasonCounts,
  progressStat,
  ratio,
  todayStat,
} from '../lib/boardStats'
import { formatKoreanDate, formatMonthDay, formatPeriod, formatWon } from '../lib/format'
import { Avatar } from './Avatar'
import { Icon } from './Icon'

export const BOARD_CARD = 'flex min-w-0 flex-col rounded-card p-5 md:p-7'

function CardTitle({ id, children }: { id: string; children: ReactNode }) {
  return (
    <h2 id={id} className="min-w-0 flex-1 text-card-title font-medium text-ink">
      {children}
    </h2>
  )
}

/** 큰 숫자 + 단위. srValue가 있으면 화면 낭독기는 그 글을 읽는다. */
function BigNumber({
  number,
  unit,
  size,
  unitClassName = 'text-ink-sub',
  srValue,
}: {
  number: string
  unit?: string
  size: 'xl' | 'lg'
  unitClassName?: string
  srValue?: string
}) {
  return (
    <p className="flex min-w-0 flex-wrap items-baseline gap-x-2">
      <span
        aria-hidden={srValue ? true : undefined}
        className={`font-light break-all text-ink ${size === 'xl' ? 'text-number-xl' : 'text-number-lg'}`}
      >
        {number}
      </span>
      {unit && (
        <span
          aria-hidden={srValue ? true : undefined}
          className={`whitespace-nowrap ${size === 'xl' ? 'text-unit-lg' : 'text-unit'} ${unitClassName}`}
        >
          {unit}
        </span>
      )}
      {srValue && <span className="sr-only">{srValue}</span>}
    </p>
  )
}

// ---------- 오늘 인증 ----------
// 숫자: 오늘 칸이 CERTIFIED인 사람 수 / 오늘 대상인 사람 수(오늘 칸이 NOT_APPLICABLE·EXEMPT인 사람은 뺀다).
// 알약: "미인증 n명"(대상 - 인증). 오늘이 기간 밖이면 숫자 대신 "–"와 기간 안내, 사람 동그라미는 그리지 않는다.
// 사람: board.rows 순서. 인증한 사람은 라임 동그라미 + 체크 표, 그 밖은 흰 동그라미(시안에는 이 두 가지뿐).
// 면제·대상 아님인 사람도 흰 동그라미로 두고, 상태는 화면 낭독기용 글로 알린다.

const PERSON_STATUS: Record<DayStatus, string> = {
  CERTIFIED: '인증',
  MISSED: '미인증',
  REJECTED: '반려',
  EXEMPT: '면제',
  NOT_APPLICABLE: '대상 아님',
  FUTURE: '아직',
}

export function TodayCard({ board, className = '' }: { board: Board; className?: string }) {
  const { inPeriod, certified, target } = todayStat(board)
  const progress = progressStat(board)
  const left = target - certified

  const pill = !inPeriod
    ? progress.stage === 'before'
      ? '아직 시작 전이에요'
      : '기간이 끝났어요'
    : target === 0
      ? '오늘 대상 없음'
      : left > 0
        ? `미인증 ${left}명`
        : '모두 인증했어요'

  return (
    <section aria-labelledby="today-card-title" className={`${BOARD_CARD} gap-2 bg-sage ${className}`}>
      <div className="flex items-center gap-3">
        <CardTitle id="today-card-title">오늘 인증</CardTitle>
        <p className="shrink-0 text-xs whitespace-nowrap text-ink">{formatKoreanDate(board.today)}</p>
      </div>
      <div className="flex flex-wrap items-end justify-between gap-x-2 gap-y-1">
        {inPeriod ? (
          <BigNumber
            size="xl"
            number={String(certified)}
            unit={`/ ${target}명`}
            unitClassName="text-ink-on-subtle"
            srValue={
              target === 0
                ? '오늘 인증할 사람이 없어요'
                : `오늘 인증할 ${target}명 중 ${certified}명 인증, ${Math.round(ratio(certified, target) * 100)}%`
            }
          />
        ) : (
          <BigNumber size="xl" number="–" srValue="오늘은 그룹 기간이 아니에요" />
        )}
        <p className="mb-1 flex h-7 shrink-0 items-center rounded-full bg-ink px-3 text-xs font-bold whitespace-nowrap text-ink-inverse">
          {pill}
        </p>
      </div>
      {inPeriod && board.rows.length > 0 && (
        <>
          <div aria-hidden="true" className="min-h-2 flex-1" />
          <ul aria-label="오늘 인증한 사람" className="grid grid-cols-5 justify-items-center gap-y-4 pt-2">
            {board.rows.map((row) => {
              const status = row.days.find((day) => day.date === board.today)?.status ?? 'MISSED'
              return <TodayPerson key={row.membershipId} name={row.displayName} status={status} />
            })}
          </ul>
        </>
      )}
    </section>
  )
}

/** Figma v6/TodayPerson(48:596). 44px 동그라미(이름 첫 글자 16 Bold) + 이름(12 Medium). */
function TodayPerson({ name, status }: { name: string; status: DayStatus }) {
  const certified = status === 'CERTIFIED'
  return (
    <li className="flex w-full min-w-0 flex-col items-center gap-2">
      <span
        aria-hidden="true"
        className={`relative flex size-11 shrink-0 items-center justify-center rounded-full text-base font-bold text-ink ${
          certified ? 'bg-lime' : 'border border-line bg-surface'
        }`}
      >
        {Array.from(name.trim())[0] ?? '?'}
        {certified && (
          <span className="absolute top-7.5 left-7.5 flex size-4.5 items-center justify-center rounded-full border-2 border-sage bg-surface">
            <Icon name="check" size={12} />
          </span>
        )}
      </span>
      <span className="w-full text-center text-xs font-medium [overflow-wrap:anywhere] text-ink">
        {name}
        <span className="sr-only"> {PERSON_STATUS[status]}</span>
      </span>
    </li>
  )
}

// ---------- 모인 기금 ----------
// 숫자: Board.fund. 부제: "정산 n건"(취소되지 않은 건수).
// 막대: 시작일~오늘의 날짜별로 ledger에서 취소되지 않은 금액의 합. 가장 큰 날 = 88px, 0원인 날은 6px(neutral/bar).
// 강조: 가장 최근 정산일(오늘 전날, 기간이 끝났으면 마지막 날)의 막대를 라임으로 칠하고 위에 "11.30 · 1,000원" 꼬리표와 줄기.
// 아래 날짜: 첫날 · 가운데 날 · 마지막 날(오늘이면 "오늘"). 칩: 사유별 건수(미인증, 반려).

const CHART_HEIGHT = 124
const BAR_MAX = 88
const BAR_MIN = 6
const BAR_WIDTH = 12
const BAR_GAP = 8
const TAG_HEIGHT = 24

export function FundCard({ board, className = '' }: { board: Board; className?: string }) {
  const days = dailyFineTotals(board)
  const max = Math.max(0, ...days.map((day) => day.amount))
  const withFine = days.filter((day) => day.amount > 0)
  const highlight = latestSettledDate(board)
  const highlightIndex = days.findIndex((day) => day.date === highlight)
  const counts = ledgerReasonCounts(board)
  const barHeight = (amount: number) => (amount > 0 ? Math.max(BAR_MIN, Math.round(BAR_MAX * ratio(amount, max))) : BAR_MIN)

  const last = days[days.length - 1]
  const middle = days[Math.floor((days.length - 1) / 2)]
  const lastLabel = last && last.date === board.today ? '오늘' : last && formatMonthDay(last.date)

  return (
    <section aria-labelledby="fund-card-title" className={`${BOARD_CARD} gap-4 bg-surface ${className}`}>
      <div className="flex flex-col gap-1">
        <CardTitle id="fund-card-title">모인 기금</CardTitle>
        <p className="text-xs text-ink-sub">정산 {activeLedgerCount(board)}건</p>
      </div>
      <BigNumber size="xl" number={formatWon(board.fund)} unit="원" />
      <div aria-hidden="true" className="min-h-2 flex-1" />
      {days.length > 0 && (
        <div className="flex min-w-0 flex-col gap-4">
          {/* 막대가 많으면(긴 기간) 막대가 가늘어진다(가장 작은 폭 2px). 차트는 꾸밈이고 같은 내용을 글로 읽어 준다. */}
          <div
            aria-hidden="true"
            className="relative flex w-full items-end"
            style={{ height: CHART_HEIGHT, gap: BAR_GAP, maxWidth: days.length * (BAR_WIDTH + BAR_GAP) - BAR_GAP }}
          >
            {days.map((day, index) => {
              const height = barHeight(day.amount)
              const isHighlight = index === highlightIndex
              return (
                <span key={day.date} className="relative flex h-full min-w-0.5 flex-1 items-end" style={{ maxWidth: BAR_WIDTH }}>
                  <span className={`block w-full rounded-md ${isHighlight ? 'bg-lime' : 'bg-neutral'}`} style={{ height }} />
                  {isHighlight && (
                    <span
                      className="absolute left-1/2 w-0.5 -translate-x-1/2 bg-ink"
                      style={{ top: TAG_HEIGHT, height: CHART_HEIGHT - TAG_HEIGHT - height }}
                    />
                  )}
                </span>
              )
            })}
            {highlightIndex >= 0 && (
              // 꼬리표는 강조 막대 위에 두되 차트 밖으로 나가지 않게 막대 위치 비율만큼 왼쪽으로 민다(왼쪽 끝 막대면 왼쪽 정렬, 오른쪽 끝이면 오른쪽 정렬).
              <span
                className="absolute top-0 flex h-6 items-center rounded-full bg-lime px-2 text-xs font-bold whitespace-nowrap text-ink"
                style={{
                  left: `${((highlightIndex + 0.5) / days.length) * 100}%`,
                  transform: `translateX(-${((highlightIndex + 0.5) / days.length) * 100}%)`,
                }}
              >
                {formatMonthDay(days[highlightIndex].date)} · {formatWon(days[highlightIndex].amount)}원
              </span>
            )}
          </div>
          <p
            aria-hidden="true"
            className="flex w-full justify-between gap-2 text-xs whitespace-nowrap text-ink-sub"
            style={{ maxWidth: days.length * (BAR_WIDTH + BAR_GAP) - BAR_GAP }}
          >
            <span>{formatMonthDay(days[0].date)}</span>
            {days.length > 2 && <span>{formatMonthDay(middle.date)}</span>}
            {days.length > 1 && <span>{lastLabel}</span>}
          </p>
          <p className="sr-only">
            {withFine.length === 0
              ? '날짜별 정산 금액: 아직 정산된 금액이 없어요.'
              : `날짜별 정산 금액(취소된 것 빼고): ${withFine
                  .map((day) => `${formatKoreanDate(day.date)} ${formatWon(day.amount)}원`)
                  .join(', ')}.`}
          </p>
        </div>
      )}
      <ul aria-label="사유별 정산 건수" className="flex flex-wrap gap-2 pt-2">
        <Chip label="미인증" value={`${counts.missed}건`} />
        <Chip label="반려" value={`${counts.rejected}건`} />
      </ul>
    </section>
  )
}

function Chip({ label, value }: { label: string; value: string }) {
  return (
    <li className="flex h-8 items-center gap-2 rounded-full bg-done-soft px-3 whitespace-nowrap">
      <span className="text-xs font-medium text-ink-sub">{label}</span>
      <span className="text-sm font-bold text-ink">{value}</span>
    </li>
  )
}

// ---------- 진행 ----------
// 숫자: dates에서 오늘이 몇 번째 날인지 / 전체 일수. 시작 전이면 0, 끝난 뒤면 전체 일수.
// 눈금: 하루 한 칸(폭 4px, 간격 4px). 지난 날과 오늘은 neutral/dark, 오늘만 길게(28px), 오지 않은 날은 border/card(18px).
// 아래: 기간 "11.17 ~ 12.08".

export function ProgressCard({ board, className = '' }: { board: Board; className?: string }) {
  const { stage, day, total } = progressStat(board)
  const { group } = board
  const stageText = stage === 'before' ? '아직 시작 전' : stage === 'after' ? '기간이 끝남' : `${total}일 중 ${day}일째`

  return (
    <section aria-labelledby="progress-card-title" className={`${BOARD_CARD} gap-2 bg-surface ${className}`}>
      <CardTitle id="progress-card-title">진행</CardTitle>
      <BigNumber
        size="lg"
        number={String(day)}
        unit={`/ ${total}일`}
        srValue={`${stageText}. 기간 ${formatKoreanDate(group.startDate)}부터 ${formatKoreanDate(group.endDate)}까지`}
      />
      <div aria-hidden="true" className="min-h-px flex-1" />
      {total > 0 && (
        <span aria-hidden="true" className="flex h-7 w-full items-end gap-1" style={{ maxWidth: total * 8 - 4 }}>
          {board.dates.map((date, index) => {
            const isToday = stage === 'during' && index === day - 1
            const passed = index < day
            return (
              <span
                key={date}
                className={`min-w-px flex-1 rounded-[3px] ${passed ? 'bg-ink' : 'bg-line'}`}
                style={{ maxWidth: 4, height: isToday ? 28 : 18 }}
              />
            )
          })}
        </span>
      )}
      <p aria-hidden="true" className="pt-1 text-xs text-ink-sub">
        {formatPeriod(group.startDate, group.endDate)}
      </p>
    </section>
  )
}

// ---------- 상한 도달 ----------
// 숫자: fines에서 capReached인 사람 수 / 구성원 수. 닿은 사람마다 알약(검정 이니셜 + 이름 + 누적 벌금).
// 아래: "상한 n원"(상한이 없는 그룹은 "상한 없음"이고 아무도 닿을 수 없어 0 / n명).

export function CapCard({ board, className = '' }: { board: Board; className?: string }) {
  const { fines, group } = board
  const cap = group.fineCap
  const capped = fines.filter((fine) => fine.capReached)
  const people = fines.length

  return (
    <section aria-labelledby="cap-card-title" className={`${BOARD_CARD} gap-2 bg-surface ${className}`}>
      <CardTitle id="cap-card-title">상한 도달</CardTitle>
      <BigNumber
        size="lg"
        number={String(capped.length)}
        unit={`/ ${people}명`}
        srValue={cap === null ? '상한이 없는 그룹이에요' : `${people}명 중 ${capped.length}명이 상한에 닿았어요`}
      />
      <div aria-hidden="true" className="min-h-px flex-1" />
      {capped.length > 0 && (
        <ul aria-label="상한에 닿은 사람" className="flex flex-wrap gap-2">
          {capped.map((fine) => (
            <li
              key={fine.membershipId}
              className="flex min-h-8 max-w-full items-center gap-2 rounded-full bg-cell-future py-1 pr-3 pl-1"
            >
              <Avatar name={fine.displayName} dark />
              <span className="min-w-0 text-sm font-medium [overflow-wrap:anywhere] text-ink">{fine.displayName}</span>
              <span className="text-sm font-bold whitespace-nowrap text-ink">{formatWon(fine.totalFine)}원</span>
            </li>
          ))}
        </ul>
      )}
      <p className="pt-1 text-xs text-ink-sub">{cap === null ? '상한 없음' : `상한 ${formatWon(cap)}원`}</p>
    </section>
  )
}
