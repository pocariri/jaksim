// 화면에 보이는 날짜·금액 형식
import type { DateString } from '../api/types'

/** '2026-12-01' -> '12.01' */
export function formatMonthDay(date: DateString): string {
  const [, month, day] = date.split('-')
  return `${month}.${day}`
}

/** '2026-12-01', '2026-12-21' -> '12.01 ~ 12.21' */
export function formatPeriod(start: DateString, end: DateString): string {
  return `${formatMonthDay(start)} ~ ${formatMonthDay(end)}`
}

/** 1234567 또는 '1234567' -> '1,234,567' (단위 '원'은 붙이지 않는다) */
export function formatWon(amount: number | string): string {
  return String(amount).replace(/\B(?=(\d{3})+(?!\d))/g, ',')
}

/** 브라우저 시각 기준 오늘 'YYYY-MM-DD' */
export function todayString(): DateString {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}
