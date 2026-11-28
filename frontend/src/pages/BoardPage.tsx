// 자리표시. 현황판(달력형 표, 순위, 벌금, 정산 내역)은 뒤 작업에서 만든다.
import { useParams } from 'react-router'

export default function BoardPage() {
  const { groupId } = useParams()
  return (
    <div className="px-8 py-6">
      <h1 className="text-title font-bold">현황판</h1>
      <p className="text-sm text-ink-sub">그룹 {groupId}</p>
    </div>
  )
}
