// /g/:groupId 오늘 인증 화면 (Figma 34:4014 인증 전, 34:4230 인증한 뒤, 34:4421 반려됨, 34:4624 면제 신청, 34:4836 방장,
// 34:5117 반려 확인 창, 34:5406 상한 도달, 34:5590 지난 반려 목록, 34:5784 면제 승인 확인 창, 34:6077 면제 거절 확인 창,
// PC 34:6538)
// 위에서부터: 오늘 영역(TodayHero 카드), 오늘 인증(PhotoUpload) 또는 기간 아님 안내(Alert Info),
// 반려된 인증(지난 날짜의 반려가 있을 때만), 친구들의 오늘 사진(TodayFeed, 기간 중에만),
// 면제 대기 목록(방장만)과 사정 면제(ExemptionSection).
// 폰: 오늘 영역은 머리말 아래 16px, 좌우 16px. 본문 좌우 16px, 위아래 20px, 구역 간격 24px. 아래 탭 줄은 앱 틀(RequireAuth)이 그린다.
// PC(md 이상): 앱 틀 안에 폭 480px 열을 가운데 두고 폰 구성을 그대로 쓴다. 친구 사진 2열은 열 폭을 반씩 채운다.
// "현황판 보기" 버튼은 없다(사장님 결정: 폰은 아래 탭 줄, PC는 사이드바에 현황판이 있다).
// 실시간 갱신(US5): useGroupEvents가 알림을 받으면 기존 화면을 둔 채 조용히 다시 불러온다.
// 반려(US6): 오늘 반려됐으면 PhotoUpload가 반려 안내와 다시 올리기를, 방장에게는 친구 사진 카드에 반려 버튼을 보여 준다.
// 벌금 상한(US7): Today에는 하루 벌금과 상한이 없어 그룹 정보(GET /api/groups/{id})를 따로 불러와 오늘 영역의
// 내 누적 벌금 아래에 보여 준다. 그 요청이 실패해도 화면은 그대로 두고 규칙 줄만 뺀다.
// 사정 면제(US8): ExemptionSection. 방장인지와 그룹 종료일은 위의 그룹 정보에서 가져온다.
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { fetchGroup, groupDetailQueryKey } from '../api/groups'
import { fetchToday, todayQueryKey } from '../api/today'
import { useGroupEvents } from '../api/useGroupEvents'
import type { GroupPhase, Today } from '../api/types'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { ExemptionSection } from '../components/ExemptionSection'
import { PhotoUpload } from '../components/PhotoUpload'
import { RejectionList } from '../components/RejectionList'
import { Spinner } from '../components/Spinner'
import { TodayFeed } from '../components/TodayFeed'
import { TodayHero, type FineRule } from '../components/TodayHero'

/** 폭 480px 열(PC). 폰에서는 화면 폭 그대로다. */
const COLUMN = 'mx-auto flex w-full flex-col md:max-w-120'
const BODY = 'flex w-full flex-col gap-6 px-4 py-5'
/** 불러오는 중·오류·볼 수 없음처럼 본문만 있는 화면 */
const SIMPLE = `${COLUMN} gap-6 px-4 py-5`

/** 그룹 기간이 아닐 때의 안내(design.md "그리지 않은 상태"). ACTIVE에는 쓰지 않는다. */
const PERIOD_NOTICE: Record<Exclude<GroupPhase, 'ACTIVE'>, string> = {
  UPCOMING: '아직 그룹 기간이 시작되지 않았어요. 시작일부터 사진을 올릴 수 있어요.',
  GRACE: '그룹 기간이 끝나서 이제 사진을 올릴 수 없어요.',
  CLOSED: '그룹 기간이 끝나서 이제 사진을 올릴 수 없어요.',
}

/** 그룹을 볼 수 없는 오류(구성원 아님 403, 없는 그룹 404)인지 */
function isNoAccessError(error: Error | null): boolean {
  return error instanceof ApiError && (error.status === 403 || error.status === 404)
}

/** 주소의 그룹 번호. 숫자가 아니면 null. */
function parseGroupId(value: string | undefined): number | null {
  return value !== undefined && /^\d{1,15}$/.test(value) ? Number(value) : null
}

export default function GroupPhonePage() {
  const groupId = parseGroupId(useParams().groupId)
  const today = useQuery({
    queryKey: todayQueryKey(groupId ?? 0),
    queryFn: ({ signal }) => fetchToday(groupId ?? 0, signal),
    enabled: groupId !== null,
    // 다른 화면에 있는 동안에는 실시간 알림을 받지 못했으므로, 들어올 때마다 (기존 데이터를 보여 주며) 다시 불러온다.
    refetchOnMount: 'always',
  })
  const noAccess = isNoAccessError(today.error)

  // 그룹을 볼 수 있을 때만 실시간 알림을 받는다.
  useGroupEvents(groupId, today.data !== undefined && !noAccess)

  if (groupId === null) {
    return <NoAccess title="그룹을 찾을 수 없어요" description="주소가 바뀌었거나 없는 그룹이에요." />
  }

  if (today.isPending) {
    return (
      <div className={SIMPLE}>
        <p role="status" className="flex items-center justify-center gap-2 py-8 text-sm text-ink-sub">
          <Spinner size={20} className="text-accent" />
          오늘 화면을 불러오는 중
        </p>
      </div>
    )
  }

  // 다시 불러오기(실시간 알림, 창 다시 보기)가 실패해도 받아 둔 데이터가 있으면 그대로 보여 준다.
  // 403·404이거나 데이터가 아직 없을 때만 오류 화면으로 바꾼다.
  if (today.isError && (noAccess || today.data === undefined)) {
    const { error } = today
    if (error instanceof ApiError && (error.status === 403 || error.status === 404)) {
      return (
        <NoAccess
          title={error.status === 403 ? '이 그룹을 볼 수 없어요' : '그룹을 찾을 수 없어요'}
          description={error.message}
        />
      )
    }
    return (
      <div className={SIMPLE}>
        <h1 className="sr-only">오늘 인증</h1>
        <div className="flex flex-col items-start gap-3">
          <Alert>{error.message}</Alert>
          <Button
            variant="secondary"
            size="small"
            loading={today.isFetching}
            onClick={() => void today.refetch()}
          >
            다시 시도
          </Button>
        </div>
      </div>
    )
  }

  return <TodayView groupId={groupId} today={today.data} />
}

function TodayView({ groupId, today }: { groupId: number; today: Today }) {
  // 하루 벌금·상한(US7), 내 역할·종료일(US8)은 만든 뒤 바뀌지 않으므로 한 번 받아 두면 된다.
  const group = useQuery({
    queryKey: groupDetailQueryKey(groupId),
    queryFn: ({ signal }) => fetchGroup(groupId, signal),
  })
  // 누적 벌금은 min(상한, 합)이므로 누적 벌금이 상한 이상이면 상한에 닿은 것이다(data-model.md "상한 도달 표시").
  const fineRule: FineRule | undefined = group.data && {
    dailyFine: group.data.dailyFine,
    fineCap: group.data.fineCap,
    capReached: group.data.fineCap !== null && today.myTotalFine >= group.data.fineCap,
  }
  // members에 내가 들어 있어도 친구 목록과 인원 수가 겹치지 않게 뺀다.
  const friends = today.members.filter((member) => member.membershipId !== today.my.membershipId)
  const everyone = [today.my, ...friends]
  const certifiedCount = everyone.filter((entry) => entry.status === 'CERTIFIED').length
  // 서버가 빼먹어도 화면이 깨지지 않게 빈 목록으로 본다.
  const rejections = today.myRejections ?? []
  const rejectedToday = rejections.find((rejection) => rejection.date === today.date) ?? null
  const pastRejections = rejections.filter((rejection) => rejection.date !== today.date)

  return (
    <div className={COLUMN}>
      <div className="px-4 pt-4">
        <TodayHero
          date={today.date}
          goal={today.goal}
          myTotalFine={today.myTotalFine}
          certifiedCount={certifiedCount}
          totalCount={everyone.length}
          fineRule={fineRule}
        />
      </div>
      <div className={BODY}>
        {today.phase === 'ACTIVE' ? (
          <PhotoUpload
            groupId={groupId}
            date={today.date}
            my={today.my}
            canUpload={today.canUpload}
            rejectedToday={rejectedToday}
          />
        ) : (
          <section aria-label="오늘 인증">
            <Alert tone="info">{PERIOD_NOTICE[today.phase]}</Alert>
          </section>
        )}
        {pastRejections.length > 0 && <RejectionList rejections={pastRejections} />}
        {today.phase === 'ACTIVE' && <TodayFeed groupId={groupId} friends={friends} date={today.date} />}
        <ExemptionSection
          groupId={groupId}
          today={today.date}
          phase={today.phase}
          myMembershipId={today.my.membershipId}
          myRole={group.data?.myRole ?? null}
          endDate={group.data?.endDate ?? null}
        />
      </div>
    </div>
  )
}

/** 없는 그룹이거나 구성원이 아닐 때(404, 403). 그룹 목록으로 돌아가는 링크를 둔다. */
function NoAccess({ title, description }: { title: string; description: string }) {
  return (
    <div className={SIMPLE}>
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
