// 현황판 표의 크기(design.md "/g/:groupId/board"): 행 머리 176px, 칸 36px, 칸 간격 4px, 카드 안쪽 24px.
// 표(CalendarTable)와 배치를 정하는 현황판 화면(BoardPage)이 함께 쓴다.

export const ROW_HEADER_WIDTH = 176
/** 칸 36px + 간격 4px */
const CELL_PITCH = 40
const CARD_PADDING = 24

/** 표를 스크롤 없이 다 보여 줄 때 카드의 폭(px). 20명 × 21일이면 표 1,016px + 안쪽 여백 48px. */
export function calendarCardWidth(dateCount: number): number {
  return ROW_HEADER_WIDTH + CELL_PITCH * dateCount + CARD_PADDING * 2
}
