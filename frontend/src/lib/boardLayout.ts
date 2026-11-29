// 현황판 표의 크기(Figma V12 시안 69:7364 Grid): 행 머리 96px, 행 머리와 칸 사이 24px, 칸 24px, 칸 간격 6px(가로·세로),
// 칸과 누적 벌금 사이 24px. 표(CalendarTable)와 현황판 화면(BoardPage)이 함께 쓴다.
// 표는 칸 간격을 border-spacing(6px)으로 두므로, 24px 간격은 6px + 안쪽 여백 18px로 만든다.
import type { DateString } from '../api/types'

/** Figma Row head 폭 */
export const ROW_HEADER_WIDTH = 96
/** 칸 간격(border-spacing) */
export const CELL_GAP = 6
/** 칸 크기(v7/size/cell) */
export const CELL_SIZE = 24
/** 행 머리 오른쪽·누적 벌금 왼쪽 안쪽 여백. 칸 간격 6px과 합쳐 24px(v8/space/table-col-gap)이 된다. */
export const COLUMN_GAP_PADDING = 18
/** 누적 벌금 칸의 가장 작은 폭: 앞 여백 18px + Figma Row summary 98px */
const SUMMARY_MIN_WIDTH = 116
/** 누적 벌금 칸의 앞 여백 18px + "상한" 알약(39px) + 알약과 금액 사이 8px */
const SUMMARY_PILL_PART = 18 + 39 + 8
/** 14px Medium 글자(Noto Sans KR)의 폭: 숫자 8px, 쉼표 3.5px, "원" 14px. "5,000원"이 50px로 Figma(49px)와 거의 맞는다. */
function amountTextWidth(text: string): number {
  let width = 0
  for (const char of text) width += char === ',' ? 3.5 : char === '원' ? 14 : 8
  return Math.ceil(width)
}

/**
 * 누적 벌금 칸의 폭. 가장 긴 금액(예: "9,999,000원")과 알약이 한 줄에 들어가게 한다.
 * 표는 table-fixed라 칸이 내용에 맞춰 늘지 않으므로, 이 폭이 모자라면 금액과 알약이 왼쪽 날짜 칸 위로 넘친다.
 */
export function summaryWidth(amountTexts: string[]): number {
  const widest = Math.max(0, ...amountTexts.map(amountTextWidth))
  return Math.max(SUMMARY_MIN_WIDTH, SUMMARY_PILL_PART + widest)
}

/** 표를 줄이지 않고 그릴 때의 가장 작은 폭(px). 카드가 이보다 좁으면 표 영역만 가로로 스크롤한다. */
export function calendarTableMinWidth(dateCount: number, summary: number = SUMMARY_MIN_WIDTH): number {
  return CELL_GAP * (dateCount + 3) + ROW_HEADER_WIDTH + COLUMN_GAP_PADDING + CELL_SIZE * dateCount + summary
}

/** 표의 가로 스크롤 영역(포커스를 받는다). 사진 창을 닫을 때 돌려줄 칸이 없으면 여기로 포커스를 옮긴다. */
export const CALENDAR_REGION_ID = 'calendar-region'

/** 표의 칸(td)에 다는 data-cell-key 값. 사진 창을 닫을 때 같은 칸을 다시 찾는 데 쓴다. */
export function cellKey(membershipId: number, date: DateString): string {
  return `${membershipId}:${date}`
}
