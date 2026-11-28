// 폰 화면의 "친구들의 오늘 사진" (Figma 10:581의 친구 사진 영역, FriendPhotoCard 7:296).
// 제목 줄(제목 + "4명 중 2명 인증") 아래 2열(가로 16px, 세로 12px 간격).
// - 인증(CERTIFIED): 1:1 사진 + 이름 + 올린 시각
// - 그 밖: 점선 빈 자리 안에 상태 배지 + 이름 + 안내 문장(미인증은 "아직 안 올렸어요")
// 사진 크게 보기(PhotoViewer)와 방장의 반려 버튼(US6)은 아직 없다.
import type { TodayEntry } from '../api/types'
import { formatKoreanDate, formatTime } from '../lib/format'
import { DayStatusBadge } from './Badge'
import { CARD } from './cardStyle'
import { CertificationPhoto } from './CertificationPhoto'
import { EmptyState } from './EmptyState'

interface TodayFeedProps {
  /** 나를 뺀 구성원(서버가 내려 준 순서) */
  friends: TodayEntry[]
  /** 오늘 날짜(Today.date) */
  date: string
}

/** 사진이 없는 칸의 안내 문장. Figma에는 미인증만 있고 나머지는 이 화면에서 정했다. */
const CAPTION: Record<Exclude<TodayEntry['status'], 'CERTIFIED'>, string> = {
  MISSED: '아직 안 올렸어요',
  REJECTED: '인증이 반려됐어요',
  EXEMPT: '오늘은 면제예요',
  NOT_APPLICABLE: '오늘은 대상이 아니에요',
  FUTURE: '아직 시작 전이에요',
}

export function TodayFeed({ friends, date }: TodayFeedProps) {
  const certifiedCount = friends.filter((friend) => friend.status === 'CERTIFIED').length

  return (
    <section aria-labelledby="today-feed-title" className="flex w-full flex-col gap-3">
      <div className="flex items-center gap-2">
        <h2 id="today-feed-title" className="min-w-0 flex-1 text-lg font-bold text-ink">
          친구들의 오늘 사진
        </h2>
        {friends.length > 0 && (
          <p className="shrink-0 text-sm whitespace-nowrap text-ink-sub">
            {friends.length}명 중 {certifiedCount}명 인증
          </p>
        )}
      </div>
      {friends.length === 0 ? (
        <div className={CARD}>
          <EmptyState
            titleAs="h3"
            title="아직 함께하는 친구가 없어요"
            description="초대 코드를 알려 주면 친구가 참여할 수 있어요."
          />
        </div>
      ) : (
        <ul className="grid grid-cols-2 gap-x-4 gap-y-3">
          {friends.map((friend) => (
            <li key={friend.membershipId} className="min-w-0">
              <FriendPhotoCard friend={friend} date={date} />
            </li>
          ))}
        </ul>
      )}
    </section>
  )
}

function FriendPhotoCard({ friend, date }: { friend: TodayEntry; date: string }) {
  const certification = friend.status === 'CERTIFIED' ? friend.certification : null

  if (certification) {
    const time = formatTime(certification.uploadedAt)
    return (
      <div className="flex flex-col gap-2">
        <CertificationPhoto
          src={certification.photoUrl}
          alt={`${friend.displayName}님의 오늘(${formatKoreanDate(date)}) 인증 사진${time ? `, ${time}에 올림` : ''}`}
          className="aspect-square rounded-xl"
        />
        <Info name={friend.displayName} caption={time || '인증했어요'} />
      </div>
    )
  }

  // 인증인데 사진 정보가 빠진 경우도 배지로 상태는 알린다.
  const status = friend.status
  return (
    <div className="flex flex-col gap-2">
      <div className="flex aspect-square w-full items-center justify-center rounded-xl border border-dashed border-line-default bg-subtle">
        {status !== 'FUTURE' && <DayStatusBadge status={status} />}
      </div>
      <Info name={friend.displayName} caption={status === 'CERTIFIED' ? '인증했어요' : CAPTION[status]} />
    </div>
  )
}

function Info({ name, caption }: { name: string; caption: string }) {
  return (
    <div className="flex min-w-0 flex-col">
      <p className="truncate text-sm font-bold text-ink">{name}</p>
      <p className="text-xs text-ink-mute">{caption}</p>
    </div>
  )
}
