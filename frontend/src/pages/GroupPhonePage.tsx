// 자리표시. 폰 화면(오늘 목표, 사진 올리기, 친구들 사진 등)은 뒤 작업에서 만든다.
import { useParams } from 'react-router'

export default function GroupPhonePage() {
  const { groupId } = useParams()
  return (
    <div className="mx-auto max-w-md px-4 py-6">
      <h1 className="text-title font-bold">오늘의 인증</h1>
      <p className="text-sm text-ink-sub">그룹 {groupId}</p>
    </div>
  )
}
