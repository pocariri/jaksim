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

/** 표를 줄이지 않고 그릴 때의 가장 작은 폭(px). 카드가 이보다 좁으면 표 영역만 가로로 스크롤한다. 22일이면 1,118px. */
export function calendarTableMinWidth(dateCount: number): number {
  return TABLE_EDGES + ROW_HEADER_WIDTH + ROW_HEADER_PADDING + CELL_PITCH * dateCount + SUMMARY_MIN_WIDTH
}

/** 표의 가로 스크롤 영역(포커스를 받는다). 사진 창을 닫을 때 돌려줄 칸이 없으면 여기로 포커스를 옮긴다. */
export const CALENDAR_REGION_ID = 'calendar-region'

/** 표의 칸(td)에 다는 data-cell-key 값. 사진 창을 닫을 때 같은 칸을 다시 찾는 데 쓴다. */
export function cellKey(membershipId: number, date: DateString): string {
  return `${membershipId}:${date}`
}
