// /g/:groupId 폰 화면 (Figma 10:581 인증 전, 10:693 인증한 뒤)
// 위에서부터: 오늘 영역(TodayHero, 화면 폭 가득), 오늘 인증(PhotoUpload) 또는 기간 아님 안내(Alert Info),
// 친구들의 오늘 사진(TodayFeed, 기간 중에만), 현황판 보기 링크.
// 폰: 본문 좌우 16px, 위아래 20px, 구역 간격 24px. PC(md 이상): 본문 최대 폭 480px 가운데.
// 반려 안내·다시 올리기·방장의 반려(US6), 사정 면제(US8), 실시간 갱신(US5)은 아직 없다.
import { useQuery } from '@tanstack/react-query'
import { Link, useParams } from 'react-router'
import { ApiError } from '../api/client'
import { fetchToday, todayQueryKey } from '../api/today'
import type { GroupPhase, Today } from '../api/types'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { PhotoUpload } from '../components/PhotoUpload'
import { Spinner } from '../components/Spinner'
import { TodayFeed } from '../components/TodayFeed'
import { TodayHero } from '../components/TodayHero'

const BODY = 'mx-auto flex w-full flex-col gap-6 px-4 py-5 md:max-w-120 md:px-0 md:py-10'

/** 그룹 기간이 아닐 때의 안내(design.md "그리지 않은 상태"). ACTIVE에는 쓰지 않는다. */
const PERIOD_NOTICE: Record<Exclude<GroupPhase, 'ACTIVE'>, string> = {
  UPCOMING: '아직 그룹 기간이 시작되지 않았어요. 시작일부터 사진을 올릴 수 있어요.',
  GRACE: '그룹 기간이 끝나서 이제 사진을 올릴 수 없어요.',
  CLOSED: '그룹 기간이 끝나서 이제 사진을 올릴 수 없어요.',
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
  })

  if (groupId === null) {
    return <NoAccess title="그룹을 찾을 수 없어요" description="주소가 바뀌었거나 없는 그룹이에요." />
  }

  if (today.isPending) {
    return (
      <div className={BODY}>
        <p role="status" className="flex items-center justify-center gap-2 py-8 text-sm text-ink-sub">
          <Spinner size={20} className="text-accent" />
          오늘 화면을 불러오는 중
        </p>
      </div>
    )
  }

  if (today.isError) {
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
      <div className={BODY}>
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
  // members에 내가 들어 있어도 친구 목록과 인원 수가 겹치지 않게 뺀다.
  const friends = today.members.filter((member) => member.membershipId !== today.my.membershipId)
  const everyone = [today.my, ...friends]
  const certifiedCount = everyone.filter((entry) => entry.status === 'CERTIFIED').length

  return (
    <div className="flex w-full flex-col">
      <TodayHero
        date={today.date}
        goal={today.goal}
        myTotalFine={today.myTotalFine}
        certifiedCount={certifiedCount}
        totalCount={everyone.length}
      />
      <div className={BODY}>
        {today.phase === 'ACTIVE' ? (
          <PhotoUpload groupId={groupId} date={today.date} my={today.my} canUpload={today.canUpload} />
        ) : (
          <section aria-label="오늘 인증">
            <Alert tone="info">{PERIOD_NOTICE[today.phase]}</Alert>
          </section>
        )}
        {today.phase === 'ACTIVE' && <TodayFeed friends={friends} date={today.date} />}
        <Link
          to={`/g/${groupId}/board`}
          className="inline-flex h-13 w-full items-center justify-center rounded-full bg-neutral px-6 text-base font-bold text-ink active:bg-neutral-pressed"
        >
          현황판 보기
        </Link>
      </div>
    </div>
  )
}

/** 없는 그룹이거나 구성원이 아닐 때(404, 403). 그룹 목록으로 돌아가는 링크를 둔다. */
function NoAccess({ title, description }: { title: string; description: string }) {
  return (
    <div className={BODY}>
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
