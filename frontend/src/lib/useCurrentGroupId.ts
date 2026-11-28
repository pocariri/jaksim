// 지금 주소가 그룹 화면(/g/:groupId, /g/:groupId/board)이면 그 그룹 번호. 아니면 null.
// PC 사이드바와 폰 아래 탭 줄이 함께 쓴다.
import { useMatch } from 'react-router'

export function useCurrentGroupId(): number | null {
  const match = useMatch('/g/:groupId/*')
  const value = match?.params.groupId
  return value !== undefined && /^\d{1,15}$/.test(value) ? Number(value) : null
}
