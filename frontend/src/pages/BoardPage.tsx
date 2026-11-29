// /g/:groupId/board 현황판(Figma 현황판 V12 시안: 5명 69:7305, 사진 크게 보기 69:8135, 20명 79:9461).
// 위에서부터: 위쪽 줄(가운데 "초대하기"), 제목 줄(경로 "내 그룹 → 현황판", 목표(h1)와 단계 배지, 오늘 날짜 알약,
// "오늘 인증하기" 링크, 규칙 한 줄), 벤토 카드 7장.
// 벤토(본문 폭 1180px 이상, PC 1440 기준 시안): 왼쪽 952 : 오른쪽 316(간격 20px).
//   왼쪽 = 인증 현황(표) 아래에 모인 기금 352 : 순위 328 : (진행 / 상한 도달) 232. 오른쪽 = 오늘 인증(세이지) 아래 정산 내역.
// 본문 720~1180px: 두 열로 쌓는다(표 / 오늘 인증 | 모인 기금 / 진행 | 상한 도달 / 순위 | 정산 내역). 720px 미만(폰): 한 열.
// 사람이 많거나(20명) 날이 길어도 같은 구성으로 세로로 늘어나고 본문이 스크롤된다. 표가 카드보다 넓으면 표 영역만 가로로 스크롤한다.
// 순위와 정산 내역은 카드 안에서 스크롤한다.
// 실시간 갱신(US5): useGroupEvents가 알림을 받으면 기존 화면을 둔 채 조용히 다시 불러온다(열린 사진 창, 스크롤, 포커스 유지).
// 반려(US6): 사진 크게 보기 창에서 그 칸의 canReject가 참일 때만 "반려" 버튼이 있고, 성공하면 창을 닫고 결과를 알린다.
// 사진 창은 칸의 uploadedAt이 있으면 날짜 옆에 올린 시각을 보여 준다.
import { useQuery } from '@tanstack/react-query'
import { useCallback, useEffect, useId, useRef, useState, type KeyboardEvent } from 'react'
import { Link, useParams } from 'react-router'
import { boardQueryKey, fetchBoard } from '../api/board'
import { ApiError } from '../api/client'
import type { Board } from '../api/types'
import { useGroupEvents } from '../api/useGroupEvents'
import { Alert } from '../components/Alert'
import { PhaseBadge, RoleBadge } from '../components/Badge'
import { Button } from '../components/Button'
import { CapCard, FundCard, ProgressCard, TodayCard } from '../components/BoardStats'
import { CalendarTable, type PhotoTarget } from '../components/CalendarTable'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { Icon } from '../components/Icon'
import { InviteCode } from '../components/InviteCode'
import { Ledger } from '../components/Ledger'
import { PhotoModal } from '../components/PhotoModal'
import { Ranking } from '../components/Ranking'
import { Spinner } from '../components/Spinner'
import { CALENDAR_REGION_ID, cellKey } from '../lib/boardLayout'
import { datesUntilToday } from '../lib/boardStats'
import { formatKoreanDate, formatWon } from '../lib/format'
import { useRailNavAnchor } from '../lib/railNavTop'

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
          <Spinner size={20} className="text-ink" />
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

  // 레일의 메뉴 묶음을 첫 카드 윗변에 맞춘다(Figma 현황판).
  const bentoRef = useRef<HTMLDivElement>(null)
  useRailNavAnchor(bentoRef)

  return (
    <div className="flex flex-col px-4 pb-12 md:pr-6 md:pl-2">
      <InviteBar inviteCode={group.inviteCode} />
      <BoardTitle board={board} />

      <div ref={bentoRef} className={BENTO}>
        <div className={WIDE_LEFT}>
          <CalendarTable
            dates={dates}
            rows={rows}
            fines={board.fines}
            today={today}
            onOpenPhoto={openPhoto}
            className="@max-[1180px]:[grid-area:table]"
          />
          <div className={WIDE_ROW}>
            <FundCard board={board} className="@max-[1180px]:[grid-area:fund]" />
            <Ranking
              ranking={board.ranking}
              fines={board.fines}
              elapsedDays={datesUntilToday(board).length}
              className="@max-[1180px]:[grid-area:rank]"
            />
            <div className={WIDE_STACK}>
              <ProgressCard board={board} className="@max-[1180px]:[grid-area:prog] @min-[1180px]:flex-1" />
              <CapCard board={board} className="@max-[1180px]:[grid-area:cap] @min-[1180px]:flex-1" />
            </div>
          </div>
        </div>
        <div className={WIDE_RIGHT}>
          <TodayCard board={board} className="@max-[1180px]:[grid-area:today]" />
          <Ledger ledger={board.ledger} className="@max-[1180px]:[grid-area:ledger] @min-[1180px]:min-h-120 @min-[1180px]:flex-1" />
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

// ---------- 배치 ----------
// 본문(main, @container) 폭 기준. 1180px 이상이면 벤토(가운데 wrapper들이 flex/grid), 그보다 좁으면 wrapper들은
// display: contents가 되어 카드들이 바깥 격자의 이름 붙은 칸(grid-area)에 놓인다.
const BENTO = [
  'mt-6 grid grid-cols-1 gap-5 md:mt-10',
  "[grid-template-areas:'table'_'today'_'fund'_'rank'_'prog'_'cap'_'ledger']",
  '@min-[720px]:grid-cols-2',
  "@min-[720px]:[grid-template-areas:'table_table'_'today_fund'_'prog_cap'_'rank_ledger']",
  '@min-[1180px]:flex @min-[1180px]:items-stretch',
].join(' ')
const WIDE_LEFT =
  'contents @min-[1180px]:flex @min-[1180px]:min-w-0 @min-[1180px]:flex-[952_1_0%] @min-[1180px]:flex-col @min-[1180px]:gap-5'
const WIDE_ROW =
  'contents @min-[1180px]:grid @min-[1180px]:min-h-108 @min-[1180px]:flex-1 @min-[1180px]:grid-cols-[minmax(0,352fr)_minmax(0,328fr)_minmax(0,232fr)] @min-[1180px]:gap-5'
const WIDE_STACK = 'contents @min-[1180px]:flex @min-[1180px]:min-w-0 @min-[1180px]:flex-col @min-[1180px]:gap-5'
const WIDE_RIGHT =
  'contents @min-[1180px]:flex @min-[1180px]:min-w-0 @min-[1180px]:flex-[316_1_0%] @min-[1180px]:flex-col @min-[1180px]:gap-5'

/**
 * 위쪽 줄(Figma Top bar, 높이 80px): 가운데 "초대하기"(흰 알약, + 아이콘). 누르면 아래에 초대 코드 카드가 열린다(펼침 버튼).
 * Figma에서 버튼은 창 가운데에 있다. 본문은 레일(72px)만큼 오른쪽에 있으므로 오른쪽 여백을 56px 더 줘서 맞춘다.
 * 예전 현황판 위쪽 줄의 "초대 코드" 알약을 옮긴 것이다. 열면 코드와 복사 버튼, 안내가 보인다.
 * Esc·바깥 누르기·버튼 다시 누르기로 닫는다. Esc로 닫으면 버튼으로 포커스를 돌려준다.
 */
function InviteBar({ inviteCode }: { inviteCode: string }) {
  const [open, setOpen] = useState(false)
  const panelId = useId()
  const wrapRef = useRef<HTMLDivElement>(null)
  const buttonRef = useRef<HTMLButtonElement>(null)

  useEffect(() => {
    if (!open) return
    function handlePointer(event: PointerEvent) {
      if (!wrapRef.current?.contains(event.target as Node)) setOpen(false)
    }
    document.addEventListener('pointerdown', handlePointer)
    return () => document.removeEventListener('pointerdown', handlePointer)
  }, [open])

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape' && open) {
      event.stopPropagation()
      setOpen(false)
      buttonRef.current?.focus()
    }
  }

  return (
    <div className="flex h-20 shrink-0 items-center justify-center md:pr-14">
      <div ref={wrapRef} className="relative" onKeyDown={handleKeyDown}>
        <button
          ref={buttonRef}
          type="button"
          aria-expanded={open}
          aria-controls={panelId}
          onClick={() => setOpen((value) => !value)}
          className="flex h-11 cursor-pointer items-center gap-2 rounded-full bg-surface pr-5 pl-4 text-sm font-medium whitespace-nowrap text-ink"
        >
          <Icon name="plus" size={18} />
          초대하기
        </button>
        <div
          id={panelId}
          hidden={!open}
          className="absolute top-full left-1/2 z-30 mt-2 w-80 max-w-[calc(100vw-2rem)] -translate-x-1/2 rounded-2xl border border-line bg-surface p-5"
        >
          {open && <InviteCode code={inviteCode} variant="popover" />}
        </div>
      </div>
    </div>
  )
}

/**
 * 제목 줄(Figma Title row): 경로("내 그룹 → 현황판", 12 Medium), 목표(h1, PC 44 Bold · 폰 22 Bold)와 단계 배지,
 * 오른쪽에 오늘 날짜 알약(표시만)과 "오늘 인증하기"(그 그룹의 오늘 인증 화면으로 가는 링크), 아래 규칙 한 줄(14, 보조 글자).
 * 내 역할(방장/구성원) 배지는 시안에 없지만, 예전 사이드바의 "지금 그룹" 상자가 사라져 단계 배지 옆에 둔다.
 */
function BoardTitle({ board }: { board: Board }) {
  const { group, today } = board
  return (
    <div className="mt-2 flex flex-col gap-3 md:mt-10">
      <nav aria-label="경로">
        <ol className="flex items-center gap-2 text-xs font-medium whitespace-nowrap">
          <li>
            <Link to="/groups" className="rounded-sm text-ink-sub">
              내 그룹
            </Link>
          </li>
          <li aria-hidden="true" className="text-ink-sub">
            →
          </li>
          <li aria-current="page" className="text-ink">
            현황판
          </li>
        </ol>
      </nav>
      <div className="flex flex-col gap-2">
        <div className="flex flex-wrap items-end gap-x-2 gap-y-3">
          <div className="mr-auto flex min-w-0 flex-wrap items-center gap-x-4 gap-y-2">
            <h1 className="min-w-0 text-title font-bold break-words text-ink md:text-display">{group.goal}</h1>
            <span className="flex items-center gap-2">
              <PhaseBadge phase={group.phase} large />
              <RoleBadge role={group.myRole} large />
            </span>
          </div>
          <div className="flex flex-wrap items-center gap-2">
            <p className="flex h-11 items-center gap-2 rounded-full bg-surface px-4 text-sm font-medium whitespace-nowrap text-ink">
              <Icon name="calendarBold" size={16} />
              오늘 {formatKoreanDate(today)}
            </p>
            <Link
              to={`/g/${group.id}`}
              className="flex h-11 items-center gap-2 rounded-full bg-ink pr-5 pl-4 text-sm font-bold whitespace-nowrap text-ink-inverse"
            >
              <Icon name="camera" size={18} />
              오늘 인증하기
            </Link>
          </div>
        </div>
        <p className="text-sm text-ink-sub">
          하루 {formatWon(group.dailyFine)}원 · {group.fineCap === null ? '상한 없음' : `상한 ${formatWon(group.fineCap)}원`} ·
          구성원 {group.memberCount}명
        </p>
      </div>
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
              className="inline-flex h-9 items-center justify-center rounded-full bg-ink px-4 text-sm font-bold text-ink-inverse"
            >
              내 그룹으로 가기
            </Link>
          }
        />
      </section>
    </div>
  )
}
