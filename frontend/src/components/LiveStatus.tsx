// 실시간 연결 상태 표시(useGroupEvents의 LiveConnection). 현황판과 폰 화면이 쓴다.
// 초록 점 + "실시간 연결됨" / 주황 점 + "다시 연결하는 중…". 색만으로 구분하지 않도록 글자를 함께 둔다.
// 맨 처음 연결을 여는 중('connecting')에는 보이는 표시를 두지 않는다.
// 재디자인 전 임시 모양이다. 자리와 모양은 재디자인 때 다시 잡는다.
//
// 화면 낭독기
// - 보이는 글자는 알림 영역이 아니다(바뀔 때마다 읽지 않는다).
// - 따로 둔 sr-only role="status"에, 상태가 ANNOUNCE_DELAY_MS 동안 그대로일 때만, 마지막으로 알린 상태와 다르면 알린다.
//   끊겼다 붙는 일이 잦아도 짧게 오가는 동안에는 읽지 않는다. 맨 처음 연결된 것은 바뀐 것이 아니므로 알리지 않는다.
import { useEffect, useState } from 'react'
import type { LiveConnection } from '../api/useGroupEvents'

/** 상태가 이만큼 그대로일 때만 화면 낭독기에 알린다. */
const ANNOUNCE_DELAY_MS = 3000

const LOOK: Record<Exclude<LiveConnection, 'connecting'>, { label: string; dot: string }> = {
  connected: { label: '실시간 연결됨', dot: 'bg-success' },
  reconnecting: { label: '다시 연결하는 중…', dot: 'bg-warning' },
}

const ANNOUNCE: Record<Exclude<LiveConnection, 'connecting'>, string> = {
  connected: '실시간 연결이 다시 이어졌어요.',
  reconnecting: '실시간 연결이 끊겨 다시 연결하는 중이에요.',
}

interface LiveStatusProps {
  connection: LiveConnection
  /** 글자 크기 등(기본 text-sm) */
  className?: string
}

export function LiveStatus({ connection, className = 'text-sm' }: LiveStatusProps) {
  const announcement = useSettledAnnouncement(connection)
  const look = connection === 'connecting' ? null : LOOK[connection]

  return (
    <>
      {look && (
        <span className={`inline-flex items-center gap-2 font-medium whitespace-nowrap text-ink-sub ${className}`}>
          <span aria-hidden="true" className={`size-2.5 shrink-0 rounded-full ${look.dot}`} />
          {look.label}
        </span>
      )}
      <span role="status" className="sr-only">
        {announcement}
      </span>
    </>
  )
}

/** 상태가 ANNOUNCE_DELAY_MS 동안 그대로이고 마지막으로 알린(또는 처음 연결된) 상태와 다를 때만 알릴 글을 바꾼다. */
function useSettledAnnouncement(connection: LiveConnection): string {
  // 마지막으로 알린 상태. 아직 알린 적이 없으면 '연결됨'을 기준으로 본다(맨 처음 연결된 것은 알리지 않는다).
  const [announced, setAnnounced] = useState<Exclude<LiveConnection, 'connecting'>>('connected')
  const [message, setMessage] = useState('')

  useEffect(() => {
    if (connection === 'connecting' || connection === announced) return
    const timer = setTimeout(() => {
      setAnnounced(connection)
      setMessage(ANNOUNCE[connection])
    }, ANNOUNCE_DELAY_MS)
    return () => clearTimeout(timer)
  }, [connection, announced])

  return message
}
