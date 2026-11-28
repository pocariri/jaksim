// /g/:groupId/board PC 현황판(Figma 26:2553 "현황판 · PC 1440 · 5명 × 22일 · 색 정리안").
// 위에서부터: 위쪽 줄(목표, 단계 배지, 규칙 한 줄 / 오늘 날짜 알약, 초대 코드 알약), 숫자 카드 4장(BoardStats),
// 인증 현황 표(CalendarTable, 줄 끝 누적 벌금), 순위(Ranking)와 정산 내역(Ledger).
// 배치: 본문 좌우 24px, 구역 간격 16px. 순위와 정산 내역은 본문이 넓으면 644 : 500 비율로 나란히, 좁으면 차례로 쌓는다.
// 사람이 많거나(20명) 날이 길어도 같은 구성으로 세로로 늘어나고 본문이 스크롤된다. 표가 카드보다 넓으면 표 영역만 가로로 스크롤한다.
// 폰 폭(md 미만)은 새 디자인이 없어 새 색과 카드 모양만 따르고 차례로 쌓는다.
// 실시간 갱신(US5): useGroupEvents가 알림을 받으면 기존 화면을 둔 채 조용히 다시 불러온다(열린 사진 창, 스크롤, 포커스 유지).
// 반려(US6): 사진 크게 보기 창에서 그 칸의 canReject가 참일 때만 "반려" 버튼이 있고, 성공하면 창을 닫고 결과를 알린다.
// 사진 창은 칸의 uploadedAt이 있으면 날짜 옆에 올린 시각을 보여 준다.
import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { boardQueryKey, fetchBoard } from '../api/board'
import { ApiError } from '../api/client'
import type { Board } from '../api/types'
import { useGroupEvents } from '../api/useGroupEvents'
import { Alert } from '../components/Alert'
import { PhaseBadge, RoleBadge } from '../components/Badge'
import { Button } from '../components/Button'
import { BoardStats } from '../components/BoardStats'
import { CalendarTable, type PhotoTarget } from '../components/CalendarTable'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { Icon } from '../components/Icon'
import { Ledger } from '../components/Ledger'
import { PhotoModal } from '../components/PhotoModal'
import { Ranking } from '../components/Ranking'
import { Spinner } from '../components/Spinner'
import { CALENDAR_REGION_ID, cellKey } from '../lib/boardLayout'
import { datesUntilToday } from '../lib/boardStats'
import { formatKoreanDate, formatWon } from '../lib/format'

const NARROW_BODY = 'mx-auto flex w-full flex-col gap-6 px-4 py-5 md:max-w-120 md:px-0 md:py-10'

/** 그룹을 볼 수 없는 오류(구성원 아님 403, 없는 그룹 404)인지 */
function isNoAccessError(error: Error | null): boolean {
  return error instanceof ApiError && (error.status === 403 || error.status === 404)
}

/** 주소의 그룹 번호. 숫자가 아니면 null. */
function parseGroupId(value: string | undefined): number | null {
  return value !== undefined && /^\d{1,15}$/.test(value) ? Number(value) : null
}

export default function BoardPage() {
  const groupId = parseGroupId(useParams().groupId)
  const board = useQuery({
    queryKey: boardQueryKey(groupId ?? 0),
    queryFn: ({ signal }) => fetchBoard(groupId ?? 0, signal),
    enabled: groupId !== null,
    // 다른 화면에 있는 동안에는 실시간 알림을 받지 못했으므로, 들어올 때마다 (기존 데이터를 보여 주며) 다시 불러온다.
    refetchOnMount: 'always',
  })
  const noAccess = isNoAccessError(board.error)

  // 그룹을 볼 수 있을 때만 실시간 알림을 받는다.
  useGroupEvents(groupId, board.data !== undefined && !noAccess)

  if (groupId === null) {
    return <NoAccess title="그룹을 찾을 수 없어요" description="주소가 바뀌었거나 없는 그룹이에요." />
  }

  if (board.isPending) {
    return (
      <div className={NARROW_BODY}>
        <p role="status" className="flex items-center justify-center gap-2 py-8 text-sm text-ink-sub">
          <Spinner size={20} className="text-accent" />
          현황판을 불러오는 중
        </p>
      </div>
    )
  }

  // 다시 불러오기(실시간 알림, 창 다시 보기)가 실패해도 받아 둔 데이터가 있으면 그대로 보여 준다.
  // 403·404이거나 데이터가 아직 없을 때만 오류 화면으로 바꾼다.
  if (board.isError && (noAccess || board.data === undefined)) {
    const { error } = board
    if (error instanceof ApiError && (error.status === 403 || error.status === 404)) {
      return (
        <NoAccess
          title={error.status === 403 ? '이 그룹을 볼 수 없어요' : '그룹을 찾을 수 없어요'}
          description={error.message}
        />
      )
    }
    return (
      <div className={NARROW_BODY}>
        <h1 className="sr-only">현황판</h1>
        <div className="flex flex-col items-start gap-3">
          <Alert>{error.message}</Alert>
          <Button
            variant="secondary"
            size="small"
            loading={board.isFetching}
            onClick={() => void board.refetch()}
          >
            다시 시도
          </Button>
        </div>
      </div>
    )
  }

  return <BoardView board={board.data} />
}

function BoardView({ board }: { board: Board }) {
  const { group, dates, rows, today } = board

  // ---------- 사진 크게 보기 ----------
  const [photo, setPhoto] = useState<PhotoTarget | null>(null)
  const [announcement, setAnnouncement] = useState('')
  // 창을 연 칸 버튼과 그 칸의 위치. 창을 연 동안 칸이 바뀔 수 있어(실시간 갱신, 반려) 위치도 기억한다.
  const triggerRef = useRef<{ button: HTMLButtonElement; key: string } | null>(null)

  const openPhoto = useCallback((target: PhotoTarget, trigger: HTMLButtonElement) => {
    triggerRef.current = { button: trigger, key: cellKey(target.membershipId, target.date) }
    setPhoto(target)
  }, [])

  // 창이 닫히면(창의 inert가 풀린 뒤) 창을 연 칸으로 포커스를 돌려준다.
  // 그 칸이 그새 버튼이 아닌 칸으로 바뀌었으면(사진을 볼 수 없게 됨) 같은 칸에 새로 생긴 버튼으로, 그것도 없으면
  // 표의 스크롤 영역으로 옮긴다. 포커스가 문서 맨 앞으로 튀지 않게 하기 위해서다.
  useEffect(() => {
    const trigger = triggerRef.current
    if (photo !== null || !trigger) return
    triggerRef.current = null
    if (trigger.button.isConnected) {
      trigger.button.focus()
      return
    }
    const sameCell = document.querySelector<HTMLElement>(`[data-cell-key="${trigger.key}"] button`)
    ;(sameCell ?? document.getElementById(CALENDAR_REGION_ID))?.focus()
  }, [photo])

  // 열린 창의 칸을 지금 데이터에서 다시 찾는다. 같은 인증이 그대로 있을 때만 그 칸의 상태와 canReject를 쓴다.
  const photoDay = photo
    ? rows
        .find((row) => row.membershipId === photo.membershipId)
        ?.days.find((day) => day.date === photo.date && day.certificationId === photo.certificationId)
    : undefined
  const livePhoto: PhotoTarget | null =
    photo && photoDay && (photoDay.status === 'CERTIFIED' || photoDay.status === 'REJECTED')
      ? { ...photo, status: photoDay.status, uploadedAt: photoDay.uploadedAt ?? photo.uploadedAt }
      : photo
  const photoCanReject = photoDay?.canReject === true

  return (
    <div className="flex flex-col pb-6">
      <BoardTopBar board={board} />

      <div className="flex flex-col gap-4 px-4 md:px-6 md:pt-2">
        <BoardStats board={board} />
        <CalendarTable dates={dates} rows={rows} fines={board.fines} today={today} onOpenPhoto={openPhoto} />
        <div className="grid grid-cols-1 gap-4 @min-[1000px]:grid-cols-[644fr_500fr]">
          <Ranking ranking={board.ranking} fines={board.fines} elapsedDays={datesUntilToday(board).length} />
          <Ledger ledger={board.ledger} />
        </div>
      </div>

      {livePhoto && (
        <PhotoModal
          target={livePhoto}
          groupId={group.id}
          today={today}
          canReject={photoCanReject}
          onClose={() => setPhoto(null)}
          onRejected={() => {
            setAnnouncement(`${livePhoto.displayName}님의 ${formatKoreanDate(livePhoto.date)} 인증을 반려했어요.`)
            setPhoto(null)
          }}
        />
      )}
      <p role="status" className="sr-only">
        {announcement}
      </p>
    </div>
  )
}

/**
 * 위쪽 줄(Figma 26:2557 Top bar, 높이 64px): 왼쪽 목표(h1)와 단계 배지, 규칙 한 줄(하루 벌금 · 상한 · 구성원 수).
 * 오른쪽 알약 두 개: 오늘 날짜, 초대 코드. 알약에는 Figma대로 옅은 그림자가 있다.
 * 내 역할(방장/구성원)은 PC에서는 사이드바의 "지금 그룹" 상자에 있으므로, 사이드바가 없는 폰 폭에서만 배지로 보인다.
 */
function BoardTopBar({ board }: { board: Board }) {
  const { group, today } = board
  return (
    <div className="flex min-h-16 flex-wrap items-center gap-x-3 gap-y-3 px-4 py-4 md:px-6 md:py-2.5">
      <div className="mr-auto flex min-w-0 flex-col">
        <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
          <h1 className="min-w-0 text-lg font-bold break-words text-ink">{group.goal}</h1>
          <PhaseBadge phase={group.phase} />
          <span className="md:hidden">
            <RoleBadge role={group.myRole} />
          </span>
        </div>
        <p className="text-xs text-ink-sub">
          하루 {formatWon(group.dailyFine)}원 · {group.fineCap === null ? '상한 없음' : `상한 ${formatWon(group.fineCap)}원`} ·
          구성원 {group.memberCount}명
        </p>
      </div>
      <p className="flex h-9 items-center gap-2 rounded-full bg-surface px-3 text-sm font-medium whitespace-nowrap text-ink shadow-pill">
        <Icon name="calendar" size={16} className="text-accent" />
        오늘 {formatKoreanDate(today)}
      </p>
      <p className="flex h-9 items-center gap-2 rounded-full bg-surface px-3 whitespace-nowrap shadow-pill">
        <span className="text-xs font-medium text-ink-sub">초대 코드</span>
        <span className="text-sm font-bold text-ink">{group.inviteCode}</span>
      </p>
    </div>
  )
}

/** 없는 그룹이거나 구성원이 아닐 때(404, 403). 내용은 보여 주지 않고 그룹 목록으로 가는 링크를 둔다. */
function NoAccess({ title, description }: { title: string; description: string }) {
  return (
    <div className={NARROW_BODY}>
      <section className={CARD}>
        <EmptyState
          titleAs="h1"
          title={title}
          description={description}
          action={
            <Link
              to="/groups"
              className="inline-flex h-9 items-center justify-center rounded-full bg-accent px-4 text-sm font-bold text-ink-inverse active:bg-accent-pressed"
            >
              내 그룹으로 가기
            </Link>
          }
        />
      </section>
    </div>
  )
}
