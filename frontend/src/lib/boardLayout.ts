// 현황판 표의 크기(Figma 26:2691 Grid): 행 머리 + 12px, 칸 36px, 칸 간격 2px, 줄 끝 누적 벌금.
// 행 머리는 Figma의 128px보다 8px 넓은 136px다. 세 글자 이름(예: 이도윤, 39px)과 방장 배지가 함께 있어도 이름이 잘리지 않게 했다.
// 표(CalendarTable)와 현황판 화면(BoardPage)이 함께 쓴다.
import type { DateString } from '../api/types'

export const ROW_HEADER_WIDTH = 136
/** 칸 36px + 간격 2px */
const CELL_PITCH = 38
/** 행 머리 오른쪽 여백. 칸 간격 2px과 합쳐 행 머리와 칸 사이가 12px이 된다. */
export const ROW_HEADER_PADDING = 10
/** 표 양 끝의 칸 간격(border-spacing) 2px × 2 */
const TABLE_EDGES = 4
/** 줄 끝 누적 벌금 칸의 가장 작은 폭: 앞 여백 10px + "상한 도달" 배지(63px) + 8px + "5,000원"(51px) */
const SUMMARY_MIN_WIDTH = 132
/** 줄 끝 누적 벌금 칸의 앞 여백 10px + "상한 도달" 배지(63px) + 배지와 금액 사이 8px */
const SUMMARY_BADGE_PART = 10 + 63 + 8
/** 14px 굵은 글자(Noto Sans KR)의 폭: 숫자 8.4px, 쉼표 3.5px, "원" 14px. "5,000원"이 51px로 Figma와 맞는다. */
function amountTextWidth(text: string): number {
  let width = 0
  for (const char of text) width += char === ',' ? 3.5 : char === '원' ? 14 : 8.4
  return Math.ceil(width)
}

/**
 * 줄 끝 누적 벌금 칸의 폭. 가장 긴 금액(예: "9,999,000원")과 배지가 한 줄에 들어가게 한다.
 * 표는 table-fixed라 칸이 내용에 맞춰 늘지 않으므로, 이 폭이 모자라면 금액과 배지가 왼쪽 날짜 칸 위로 넘친다.
 */
export function summaryWidth(amountTexts: string[]): number {
  const widest = Math.max(0, ...amountTexts.map(amountTextWidth))
  return Math.max(SUMMARY_MIN_WIDTH, SUMMARY_BADGE_PART + widest + 4)
}

/** 표를 줄이지 않고 그릴 때의 가장 작은 폭(px). 카드가 이보다 좁으면 표 영역만 가로로 스크롤한다. 22일이면 1,118px. */
export function calendarTableMinWidth(dateCount: number, summary: number = SUMMARY_MIN_WIDTH): number {
  return TABLE_EDGES + ROW_HEADER_WIDTH + ROW_HEADER_PADDING + CELL_PITCH * dateCount + summary
}

/** 표의 가로 스크롤 영역(포커스를 받는다). 사진 창을 닫을 때 돌려줄 칸이 없으면 여기로 포커스를 옮긴다. */
export const CALENDAR_REGION_ID = 'calendar-region'

/** 표의 칸(td)에 다는 data-cell-key 값. 사진 창을 닫을 때 같은 칸을 다시 찾는 데 쓴다. */
export function cellKey(membershipId: number, date: DateString): string {
  return `${membershipId}:${date}`
}
