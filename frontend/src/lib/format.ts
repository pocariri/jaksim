// 화면에 보이는 날짜·금액 형식
import type { DateString, DateTimeString } from '../api/types'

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

const WEEKDAYS = ['일', '월', '화', '수', '목', '금', '토']

/** '2026-12-01' -> '화'. 날짜 글자만으로 계산하므로 브라우저 시간대와 관계없다. */
export function formatWeekday(date: DateString): string {
  const [year, month, day] = date.split('-').map(Number)
  return WEEKDAYS[new Date(Date.UTC(year, month - 1, day)).getUTCDay()]
}

/** '2026-12-01' -> '12월 1일 (화)'. 날짜 글자만으로 계산하므로 브라우저 시간대와 관계없다. */
export function formatKoreanDate(date: DateString): string {
  const [, month, day] = date.split('-').map(Number)
  return `${month}월 ${day}일 (${formatWeekday(date)})`
}

/** '2026-12-01' -> '12.01 (화)' (현황판의 기간, 정산 내역 날짜) */
export function formatMonthDayWeekday(date: DateString): string {
  return `${formatMonthDay(date)} (${formatWeekday(date)})`
}

const TIME_FORMAT = new Intl.DateTimeFormat('ko-KR', {
  hour: 'numeric',
  minute: '2-digit',
  timeZone: 'Asia/Seoul',
})

/** '2026-12-01T14:31:00+09:00' -> '오후 2:31'. 서비스가 한국 시각 기준이므로 한국 시각으로 보여 준다. */
export function formatTime(dateTime: DateTimeString): string {
  const parsed = new Date(dateTime)
  if (Number.isNaN(parsed.getTime())) return ''
  return TIME_FORMAT.format(parsed)
}

const DATE_TIME_FORMAT = new Intl.DateTimeFormat('ko-KR', {
  month: 'long',
  day: 'numeric',
  hour: 'numeric',
  minute: '2-digit',
  timeZone: 'Asia/Seoul',
})

/** '2026-12-01T14:31:00+09:00' -> '12월 1일 오후 2:31'. 한국 시각으로 보여 준다. 읽을 수 없으면 ''. */
export function formatDateTime(dateTime: DateTimeString): string {
  const parsed = new Date(dateTime)
  if (Number.isNaN(parsed.getTime())) return ''
  return DATE_TIME_FORMAT.format(parsed)
}

/** 브라우저 시각 기준 오늘 'YYYY-MM-DD' */
export function todayString(): DateString {
  const now = new Date()
  const month = String(now.getMonth() + 1).padStart(2, '0')
  const day = String(now.getDate()).padStart(2, '0')
  return `${now.getFullYear()}-${month}-${day}`
}
