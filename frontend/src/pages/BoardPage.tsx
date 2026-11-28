// /g/:groupId/board PC 현황판 (Figma 12:3154 5명 × 14일, 12:1133 20명 × 21일, 12:3606 사진 크게 보기)
// 위에서부터: 그룹 정보(단계·역할 배지, 목표, 기간·일수·인원·초대 코드), 숫자 카드 4개(FineSummary),
// 인증 현황 표(CalendarTable), 벌금 순위(Ranking)와 정산 내역(Ledger).
// 배치(design.md): 본문 바깥 여백 32px, 구역 간격 24px.
// - 표 카드 옆에 순위 카드가 들어갈 자리가 있으면 옆에 두고 정산 내역은 그 아래 폭 가득(5명 크기).
// - 없으면 표 아래에 순위와 정산 내역을 반씩 놓는다(20명 크기). 반씩 놓을 폭도 없으면(폰 등) 차례로 쌓는다.
// 실시간 갱신(US5): useGroupEvents가 알림을 받으면 기존 화면을 둔 채 조용히 다시 불러온다(열린 사진 창, 스크롤, 포커스 유지).
// 반려(US6): 사진 크게 보기 창에서 그 칸의 canReject가 참일 때만 "반려" 버튼이 있고, 성공하면 창을 닫고 결과를 알린다.
// 면제(US8)는 아직 없다.
// 실시간 연결 상태(LiveStatus): 그룹 정보의 배지 줄 끝에 둔다. 그룹을 볼 수 없을 때(403·404·오류 안내)는 두지 않는다.
// 사진 창은 칸의 uploadedAt이 있으면 날짜 옆에 올린 시각을 보여 준다.
import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useLayoutEffect, useRef, useState } from 'react'
import { Link, useParams } from 'react-router'
import { boardQueryKey, fetchBoard } from '../api/board'
import { ApiError } from '../api/client'
import type { Board } from '../api/types'
import { useGroupEvents, type LiveConnection } from '../api/useGroupEvents'
import { Alert } from '../components/Alert'
import { PhaseBadge, RoleBadge } from '../components/Badge'
import { Button } from '../components/Button'
import { CalendarTable, type PhotoTarget } from '../components/CalendarTable'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { FineSummary } from '../components/FineSummary'
import { Ledger } from '../components/Ledger'
import { LiveStatus } from '../components/LiveStatus'
import { PhotoModal } from '../components/PhotoModal'
import { Ranking } from '../components/Ranking'
import { Spinner } from '../components/Spinner'
import { CALENDAR_REGION_ID, calendarCardWidth, cellKey } from '../lib/boardLayout'
import { formatKoreanDate, formatMonthDayWeekday } from '../lib/format'

const BODY = 'flex w-full flex-col gap-6 px-4 py-5 md:p-8'
const NARROW_BODY = 'mx-auto flex w-full flex-col gap-6 px-4 py-5 md:max-w-120 md:px-0 md:py-10'

/** 순위 카드의 가장 작은 폭(px): RankRow 기본 폭 400px + 카드 안쪽 여백 48px */
const RANKING_MIN_WIDTH = 448
const SECTION_GAP = 24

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
  const connection = useGroupEvents(groupId, board.data !== undefined && !noAccess)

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

  return <BoardView board={board.data} connection={connection} />
}

type Layout = 'side' | 'halves' | 'stack'

function BoardView({ board, connection }: { board: Board; connection: LiveConnection }) {
  const { group, dates, rows, today } = board

  // ---------- 배치: 본문 폭을 재서 정한다 ----------
  const bodyRef = useRef<HTMLDivElement>(null)
  const [contentWidth, setContentWidth] = useState(0)

  useLayoutEffect(() => {
    const body = bodyRef.current
    if (!body) return
    const measure = () => {
      const style = getComputedStyle(body)
      setContentWidth(body.clientWidth - parseFloat(style.paddingLeft) - parseFloat(style.paddingRight))
    }
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(body)
    return () => observer.disconnect()
  }, [])

  const tableCardWidth = calendarCardWidth(dates.length)
  const layout: Layout =
    contentWidth >= tableCardWidth + SECTION_GAP + RANKING_MIN_WIDTH
      ? 'side'
      : contentWidth >= RANKING_MIN_WIDTH * 2 + SECTION_GAP
        ? 'halves'
        : 'stack'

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

  const calendar = (
    <CalendarTable
      dates={dates}
      rows={rows}
      today={today}
      onOpenPhoto={openPhoto}
      className={layout === 'side' ? 'shrink-0' : 'w-full'}
    />
  )
  const ranking = <Ranking ranking={board.ranking} fines={board.fines} />

  return (
    <div ref={bodyRef} className={BODY}>
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-center gap-2">
          <PhaseBadge phase={group.phase} />
          <RoleBadge role={group.myRole} />
          <LiveStatus connection={connection} className="text-sm md:text-base" />
        </div>
        <h1 className="text-title font-bold break-words text-ink md:text-display">{group.goal}</h1>
        <p className="text-base text-ink-sub">
          {formatMonthDayWeekday(group.startDate)} ~ {formatMonthDayWeekday(group.endDate)} · {dates.length}일 ·
          구성원 {group.memberCount}명 · 초대 코드 {group.inviteCode}
        </p>
      </div>

      <FineSummary board={board} />

      {layout === 'side' && (
        <>
          <div className="flex items-start gap-6">
            {calendar}
            <Ranking ranking={board.ranking} fines={board.fines} className="flex-1" />
          </div>
          <Ledger ledger={board.ledger} scroll="limit" />
        </>
      )}
      {layout === 'halves' && (
        <>
          {calendar}
          <div className="grid grid-cols-2 gap-6">
            {ranking}
            <Ledger ledger={board.ledger} scroll="fill" />
          </div>
        </>
      )}
      {layout === 'stack' && (
        <>
          {calendar}
          {ranking}
          <Ledger ledger={board.ledger} scroll="limit" />
        </>
      )}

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
