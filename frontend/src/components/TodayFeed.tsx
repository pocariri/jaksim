// 오늘 인증 화면의 "친구들의 오늘 사진" (Figma 34:4014의 친구 사진 영역, v3/FriendPhotoCard 30:700, 방장 화면 34:4836).
// 제목 줄(제목 + "4명 중 2명 인증") 아래 2열(가로 16px, 세로 12px 간격). 카드는 열 폭을 반씩 채운다(폰 156px, PC 216px).
// - 인증(CERTIFIED): 1:1 사진 + 이름 + 올린 시각
//   + Viewer=Owner: certification.canReject가 참일 때만 "반려" 버튼(연회색 보조, 작은 것, 폭 가득).
//     누르면 반려 확인 창(RejectDialog)이 뜬다.
// - 그 밖: 점선 빈 자리(bg/page + border/card 점선) 안에 상태 배지 + 이름 + 안내 문장(미인증은 "아직 안 올렸어요")
// - 이름은 12자까지다. 자르지 않고 줄을 바꿔 다 보여 준다.
// 반려에 성공하면 그 카드를 "반려됨"으로 바로 바꾸고(서버에서도 다시 불러온다), 포커스를 그 카드로 옮기고,
// 결과를 role="status"로 알린다. 사진 크게 보기(PhotoViewer)는 폰 화면에 아직 없다.
import { useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState } from 'react'
import { todayQueryKey } from '../api/today'
import type { Certification, Today, TodayEntry } from '../api/types'
import { formatKoreanDate, formatTime } from '../lib/format'
import { DayStatusBadge } from './Badge'
import { Button } from './Button'
import { CARD } from './cardStyle'
import { CertificationPhoto } from './CertificationPhoto'
import { EmptyState } from './EmptyState'
import { RejectDialog, type RejectTarget } from './RejectDialog'

interface TodayFeedProps {
  groupId: number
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

/**
 * 반려한 인증을 오늘 화면 데이터에서 바로 뺀다. TodayEntry.certification에는 인정된 인증만 담기므로(contracts/api.md)
 * 그 사람의 오늘 상태를 반려로 두고 사진을 비운다. 서버에서 다시 불러오면 서버 값으로 바뀐다.
 */
function applyRejection(today: Today | undefined, rejected: Certification): Today | undefined {
  if (!today) return today
  const update = (entry: TodayEntry): TodayEntry =>
    entry.certification?.id === rejected.id ? { ...entry, status: 'REJECTED', certification: null } : entry
  return { ...today, my: update(today.my), members: today.members.map(update) }
}

export function TodayFeed({ groupId, friends, date }: TodayFeedProps) {
  const queryClient = useQueryClient()
  const certifiedCount = friends.filter((friend) => friend.status === 'CERTIFIED').length
  const listRef = useRef<HTMLUListElement>(null)

  // 반려 확인 창을 연 카드. membershipId는 반려 뒤 포커스를 옮길 카드다.
  const [rejecting, setRejecting] = useState<(RejectTarget & { membershipId: number }) | null>(null)
  const [announcement, setAnnouncement] = useState('')
  // 확인 창이 닫힌 뒤 포커스를 옮길 카드. 반려에 성공하면 반려 버튼이 사라지므로 늘 카드로 옮기고(always),
  // 취소했을 때는 확인 창이 누른 버튼으로 돌려주되 그 버튼이 그새 사라졌을 때만(실시간 갱신 등) 카드로 옮긴다.
  // 확인 창이 닫히는 렌더(rejecting이 null이 됨) 뒤에 처리한다. 확인 창의 정리(누른 버튼으로 돌려주기)가 먼저 돈다.
  const focusRequest = useRef<{ membershipId: number; always: boolean } | null>(null)

  useEffect(() => {
    const request = focusRequest.current
    if (rejecting !== null || request === null) return
    focusRequest.current = null
    const active = document.activeElement
    const lost = active === null || active === document.body
    if (request.always || lost) {
      listRef.current?.querySelector<HTMLElement>(`[data-member-card="${request.membershipId}"]`)?.focus()
    }
  }, [rejecting])

  function handleRejected(target: RejectTarget & { membershipId: number }, certification: Certification) {
    queryClient.setQueryData<Today>(todayQueryKey(groupId), (old) => applyRejection(old, certification))
    setRejecting(null)
    focusRequest.current = { membershipId: target.membershipId, always: true }
    setAnnouncement(`${target.displayName}님의 오늘 인증을 반려했어요.`)
  }

  return (
    <section aria-labelledby="today-feed-title" className="flex w-full flex-col gap-3">
      <div className="flex items-center gap-2">
        <h2 id="today-feed-title" className="min-w-0 flex-1 text-card-title font-medium text-ink">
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
        <ul ref={listRef} className="grid grid-cols-2 gap-x-4 gap-y-3">
          {friends.map((friend) => (
            <li key={friend.membershipId} className="min-w-0">
              <FriendPhotoCard
                friend={friend}
                date={date}
                onReject={(certification) =>
                  setRejecting({
                    certificationId: certification.id,
                    displayName: friend.displayName,
                    date,
                    membershipId: friend.membershipId,
                  })
                }
              />
            </li>
          ))}
        </ul>
      )}
      <p role="status" className="sr-only">
        {announcement}
      </p>
      {rejecting && (
        <RejectDialog
          groupId={groupId}
          target={rejecting}
          today={date}
          onCancel={() => {
            focusRequest.current = { membershipId: rejecting.membershipId, always: false }
            setRejecting(null)
          }}
          onRejected={(certification) => handleRejected(rejecting, certification)}
        />
      )}
    </section>
  )
}

function FriendPhotoCard({
  friend,
  date,
  onReject,
}: {
  friend: TodayEntry
  date: string
  onReject: (certification: Certification) => void
}) {
  const certification = friend.status === 'CERTIFIED' ? friend.certification : null
  // 반려에 성공하면 포커스를 이 틀로 옮긴다(tabIndex=-1: Tab 순서에는 들지 않는다).
  const frame = {
    'data-member-card': friend.membershipId,
    tabIndex: -1,
    className: 'flex flex-col gap-2 rounded-xl',
  }

  if (certification) {
    const time = formatTime(certification.uploadedAt)
    return (
      <div {...frame}>
        <CertificationPhoto
          src={certification.photoUrl}
          alt={`${friend.displayName}님의 오늘(${formatKoreanDate(date)}) 인증 사진${time ? `, ${time}에 올림` : ''}`}
          className="aspect-square rounded-xl"
        />
        <Info name={friend.displayName} caption={time || '인증했어요'} />
        {certification.canReject && (
          <Button
            variant="secondary"
            size="small"
            className="w-full"
            aria-label={`${friend.displayName}님의 오늘 인증 반려`}
            aria-haspopup="dialog"
            onClick={() => onReject(certification)}
          >
            반려
          </Button>
        )}
      </div>
    )
  }

  // 인증인데 사진 정보가 빠진 경우도 배지로 상태는 알린다.
  const status = friend.status
  return (
    <div {...frame}>
      <div className="flex aspect-square w-full items-center justify-center rounded-xl border border-dashed border-line bg-page">
        {status !== 'FUTURE' && <DayStatusBadge status={status} />}
      </div>
      <Info name={friend.displayName} caption={status === 'CERTIFIED' ? '인증했어요' : CAPTION[status]} />
    </div>
  )
}

function Info({ name, caption }: { name: string; caption: string }) {
  return (
    <div className="flex min-w-0 flex-col">
      <p className="text-sm font-bold [overflow-wrap:anywhere] text-ink">{name}</p>
      <p className="text-xs text-ink-sub">{caption}</p>
    </div>
  )
}
