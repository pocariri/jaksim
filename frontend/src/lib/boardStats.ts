// 현황판 숫자 카드와 미니 차트, 순위 막대의 값. 모두 Board 응답(contracts/api.md "PC 현황판")에서만 계산한다.
import type { Board, DateString } from '../api/types'

/** 오늘 인증: 오늘 칸이 CERTIFIED인 사람 / 오늘 대상인 사람(오늘 칸이 NOT_APPLICABLE·EXEMPT인 사람은 뺀다). */
export interface TodayStat {
  /** 오늘이 그룹 기간(dates) 안인지 */
  inPeriod: boolean
  certified: number
  /** 오늘 대상인 사람 수 */
  target: number
}

export function todayStat(board: Board): TodayStat {
  const { rows, today, dates } = board
  if (!dates.includes(today)) return { inPeriod: false, certified: 0, target: 0 }
  let certified = 0
  let target = 0
  for (const row of rows) {
    const status = row.days.find((day) => day.date === today)?.status
    // 오늘 칸이 없거나(받지 못함) 대상이 아닌 칸은 세지 않는다. FUTURE는 오늘 칸에 오지 않지만 함께 뺀다.
    if (status === undefined || status === 'NOT_APPLICABLE' || status === 'EXEMPT' || status === 'FUTURE') continue
    target += 1
    if (status === 'CERTIFIED') certified += 1
  }
  return { inPeriod: true, certified, target }
}

/** 그룹 기간 가운데 오늘까지(오늘 포함) 지난 날. 시작 전이면 빈 배열, 끝난 뒤면 기간 전체. */
export function datesUntilToday(board: Board): DateString[] {
  return board.dates.filter((date) => date <= board.today)
}

/** 모인 기금 미니 막대: 시작일~오늘의 날짜별로 ledger에서 취소되지 않은 금액의 합. */
export function dailyFineTotals(board: Board): { date: DateString; amount: number }[] {
  const byDate = new Map<DateString, number>()
  for (const entry of board.ledger) {
    if (entry.cancelled) continue
    byDate.set(entry.date, (byDate.get(entry.date) ?? 0) + entry.amount)
  }
  return datesUntilToday(board).map((date) => ({ date, amount: byDate.get(date) ?? 0 }))
}

/**
 * 모인 기금 차트의 강조 막대: 가장 최근 정산일. 정산은 그날이 지난 자정에 하므로 오늘보다 앞선 날 가운데 가장 늦은 날이다.
 * (오늘은 아직 정산 전이라 값이 없다.) 기간이 끝났으면 마지막 날. 지난 날이 없으면(첫날·시작 전) null.
 */
export function latestSettledDate(board: Board): DateString | null {
  const settled = board.dates.filter((date) => date < board.today)
  return settled.length > 0 ? settled[settled.length - 1] : null
}

/** 사유별 정산 건수(취소된 것은 뺀다). 모인 기금 카드 아래의 "미인증 n건", "반려 n건" 칩. */
export function ledgerReasonCounts(board: Board): { missed: number; rejected: number } {
  let missed = 0
  let rejected = 0
  for (const entry of board.ledger) {
    if (entry.cancelled) continue
    if (entry.reason === 'MISSED') missed += 1
    else if (entry.reason === 'REJECTED') rejected += 1
  }
  return { missed, rejected }
}

/** 취소되지 않은 정산 건수 */
export function activeLedgerCount(board: Board): number {
  return board.ledger.filter((entry) => !entry.cancelled).length
}

/**
 * 진행: 오늘이 기간의 몇 번째 날인지.
 * 시작 전이면 day 0, 끝난 뒤면 day = 전체 일수(모든 날이 지났다).
 */
export interface ProgressStat {
  stage: 'before' | 'during' | 'after'
  day: number
  total: number
}

export function progressStat(board: Board): ProgressStat {
  const { dates, today } = board
  const total = dates.length
  const index = dates.indexOf(today)
  if (index >= 0) return { stage: 'during', day: index + 1, total }
  if (total > 0 && today < dates[0]) return { stage: 'before', day: 0, total }
  return { stage: 'after', day: total, total }
}

/** 0~1 사이로 자른 비율. 나누는 수가 0이면 0. */
export function ratio(part: number, whole: number): number {
  if (whole <= 0) return 0
  return Math.min(1, Math.max(0, part / whole))
}
