// /groups 내 그룹 목록 (Figma 폰 34:2814 목록, 34:3063 그룹 만들기, 34:3171 만든 직후, 34:3331 빈 상태 /
// PC 34:3593, 34:3731, 34:3912, 34:3990). 카드는 카드 공통(CARD), 폰에는 아래 탭 줄이 없다.
// 위에서부터: 제목 줄, [그룹 만들기 폼 | 만든 직후 안내], [빈 상태], 초대 코드로 참여(항상 보임), 그룹 목록.
// Figma의 그룹 만들기·만든 직후 프레임에는 "초대 코드로 참여"와 제목 줄의 "그룹 만들기" 버튼이 없지만, 지금 있는 동작을
// 빼지 않기 위해 그대로 둔다.
// 폰: 좌우 16px, 위아래 20px, 카드 간격 16px, 목록 간격 12px.
// PC(md 이상): 앱 틀 안, 위쪽 줄 없이 본문 폭 720px 가운데, 위 여백 40px, 구역 간격 24px, 그룹 카드 2열(간격 16px).
// 그룹을 고르거나 참여하면 그 그룹의 폰 화면(/g/:groupId)으로 간다(tasks.md T020, spec US1-4).
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { flushSync } from 'react-dom'
import { Link, useNavigate } from 'react-router'
import { createGroup, fetchGroups, groupsQueryKey, joinGroup, toSummary } from '../api/groups'
import type { GroupDetail, GroupSummary } from '../api/types'
import { Alert } from '../components/Alert'
import { Button } from '../components/Button'
import { CARD } from '../components/cardStyle'
import { EmptyState } from '../components/EmptyState'
import { GroupListItem } from '../components/GroupListItem'
import { Icon } from '../components/Icon'
import { Input } from '../components/Input'
import { InviteCode } from '../components/InviteCode'
import { Spinner } from '../components/Spinner'
import { formatPeriod, formatWon, todayString } from '../lib/format'

type Panel = { kind: 'none' } | { kind: 'create' } | { kind: 'created'; group: GroupDetail }

export default function GroupsPage() {
  const queryClient = useQueryClient()
  const groups = useQuery({
    queryKey: groupsQueryKey,
    queryFn: ({ signal }) => fetchGroups(signal),
  })
  const [panel, setPanel] = useState<Panel>({ kind: 'none' })
  // 폼을 닫은 뒤 포커스를 "그룹 만들기" 버튼(제목 줄 또는 빈 상태 안)으로 돌려준다.
  const openerRef = useRef<HTMLButtonElement>(null)

  /** 만들거나 참여한 그룹을 목록 맨 위에 바로 넣고, 서버 목록도 다시 불러온다. */
  function addToList(group: GroupDetail) {
    queryClient.setQueryData<GroupSummary[]>(groupsQueryKey, (old) =>
      old ? [toSummary(group), ...old.filter((item) => item.id !== group.id)] : old,
    )
    void queryClient.invalidateQueries({ queryKey: groupsQueryKey })
  }

  const isEmpty = groups.isSuccess && groups.data.length === 0
  const showEmpty = isEmpty && panel.kind === 'none'
  const openCreate = () => setPanel({ kind: 'create' })

  return (
    <div className="mx-auto flex w-full flex-col gap-4 px-4 py-5 md:max-w-180 md:gap-6 md:px-0 md:py-10">
      <div className="flex items-center gap-2">
        <h1 className="min-w-0 flex-1 text-title font-bold text-ink">내 그룹</h1>
        {panel.kind !== 'create' && !showEmpty && (
          <Button
            ref={openerRef}
            size="small"
            icon={<Icon name="plus" size={16} />}
            onClick={openCreate}
          >
            그룹 만들기
          </Button>
        )}
      </div>

      {panel.kind === 'create' && (
        <CreateGroupForm
          onCancel={() => {
            // 폼이 사라지기 전에 버튼을 다시 그려 두고 바로 포커스를 옮긴다.
            flushSync(() => setPanel({ kind: 'none' }))
            openerRef.current?.focus()
          }}
          onCreated={(group) => {
            addToList(group)
            setPanel({ kind: 'created', group })
          }}
        />
      )}
      {panel.kind === 'created' && <CreatedCard key={panel.group.id} group={panel.group} />}

      {showEmpty && (
        <section className={CARD} aria-label="내 그룹">
          <EmptyState
            title="아직 그룹이 없어요"
            description="그룹을 만들거나 초대 코드로 참여해 보세요."
            action={
              <Button ref={openerRef} size="small" onClick={openCreate}>
                그룹 만들기
              </Button>
            }
          />
        </section>
      )}

      <JoinCard onJoined={addToList} />

      {groups.isPending && (
        <p role="status" className="flex items-center justify-center gap-2 py-8 text-sm text-ink-sub">
          <Spinner size={20} className="text-accent" />
          그룹을 불러오는 중
        </p>
      )}
      {groups.isError && (
        <div className="flex flex-col items-start gap-3">
          <Alert>{groups.error.message}</Alert>
          <Button
            variant="secondary"
            size="small"
            loading={groups.isFetching}
            onClick={() => void groups.refetch()}
          >
            다시 시도
          </Button>
        </div>
      )}
      {groups.isSuccess && groups.data.length > 0 && (
        // grid-cols-1을 꼭 둔다(아래 TwoColumns와 같은 까닭). 띄어쓰기 없는 긴 목표가 열을 넓혀 폰 폭에서 넘치지 않게 한다.
        <ul aria-label="내 그룹 목록" className="grid grid-cols-1 gap-3 md:grid-cols-2 md:gap-4">
          {groups.data.map((group) => (
            <li key={group.id} className="flex">
              <GroupListItem group={group} />
            </li>
          ))}
        </ul>
      )}
    </div>
  )
}

// ---------- 그룹 만들기 폼 ----------

type CreateField = 'goal' | 'startDate' | 'endDate' | 'dailyFine' | 'fineCap'
type CreateValues = Record<CreateField, string>
type CreateErrors = Partial<Record<CreateField, string>>

const CREATE_FIELDS: CreateField[] = ['goal', 'startDate', 'endDate', 'dailyFine', 'fineCap']

/** spec.md FR-005, FR-006과 서버 검사와 같은 규칙, 같은 문장. 최종 판단은 서버가 한다. */
function validateCreate(values: CreateValues): CreateErrors {
  const errors: CreateErrors = {}
  if (values.goal.trim() === '') errors.goal = '목표를 입력해 주세요.'
  else if (values.goal.length > 50) errors.goal = '목표는 50자 이하로 입력해 주세요.'
  if (values.startDate === '') errors.startDate = '시작일을 입력해 주세요.'
  else if (values.startDate < todayString()) errors.startDate = '시작일은 오늘이거나 그 뒤여야 해요.'
  if (values.endDate === '') errors.endDate = '종료일을 입력해 주세요.'
  else if (values.startDate !== '' && values.endDate < values.startDate) {
    errors.endDate = '종료일은 시작일과 같거나 그 뒤여야 해요.'
  }
  const dailyFine = Number(values.dailyFine)
  if (values.dailyFine === '') errors.dailyFine = '하루 벌금을 입력해 주세요.'
  else if (dailyFine < 1) errors.dailyFine = '하루 벌금은 1원 이상이어야 해요.'
  if (values.fineCap !== '' && !errors.dailyFine && Number(values.fineCap) < dailyFine) {
    errors.fineCap = '벌금 상한은 하루 벌금 이상이어야 해요.'
  }
  return errors
}

function CreateGroupForm({
  onCancel,
  onCreated,
}: {
  onCancel: () => void
  onCreated: (group: GroupDetail) => void
}) {
  const [values, setValues] = useState<CreateValues>({
    goal: '',
    startDate: '',
    endDate: '',
    dailyFine: '',
    fineCap: '',
  })
  const [errors, setErrors] = useState<CreateErrors>({})
  const refs = {
    goal: useRef<HTMLInputElement>(null),
    startDate: useRef<HTMLInputElement>(null),
    endDate: useRef<HTMLInputElement>(null),
    dailyFine: useRef<HTMLInputElement>(null),
    fineCap: useRef<HTMLInputElement>(null),
  }
  const goalRef = refs.goal

  // 폼이 열리면 첫 칸으로 포커스를 옮긴다.
  useEffect(() => {
    goalRef.current?.focus()
  }, [goalRef])

  const mutation = useMutation({ mutationFn: createGroup, onSuccess: onCreated })

  function change(field: CreateField, value: string) {
    setValues((prev) => ({ ...prev, [field]: value }))
    setErrors((prev) => ({ ...prev, [field]: undefined }))
  }

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (mutation.isPending) return
    const next = validateCreate(values)
    setErrors(next)
    const firstInvalid = CREATE_FIELDS.find((field) => next[field])
    if (firstInvalid) {
      refs[firstInvalid].current?.focus()
      return
    }
    mutation.mutate({
      goal: values.goal,
      startDate: values.startDate,
      endDate: values.endDate,
      dailyFine: Number(values.dailyFine),
      ...(values.fineCap !== '' && { fineCap: Number(values.fineCap) }),
    })
  }

  const today = todayString()

  return (
    <form noValidate onSubmit={handleSubmit} aria-labelledby="create-group-title" className={CARD}>
      <h2 id="create-group-title" className="text-lg font-bold text-ink">
        그룹 만들기
      </h2>
      <Input
        ref={refs.goal}
        label="목표"
        name="goal"
        value={values.goal}
        onValueChange={(value) => change('goal', value)}
        error={errors.goal}
        helper="50자까지"
        placeholder="예: 매일 30분 운동하기"
        maxLength={50}
        autoComplete="off"
      />
      <TwoColumns>
        <Input
          ref={refs.startDate}
          type="date"
          label="시작일"
          name="startDate"
          value={values.startDate}
          onValueChange={(value) => change('startDate', value)}
          error={errors.startDate}
          helper="오늘이거나 그 뒤"
          min={today}
        />
        <Input
          ref={refs.endDate}
          type="date"
          label="종료일"
          name="endDate"
          value={values.endDate}
          onValueChange={(value) => change('endDate', value)}
          error={errors.endDate}
          helper="시작일과 같거나 그 뒤"
          min={values.startDate || today}
        />
      </TwoColumns>
      <TwoColumns>
        <Input
          ref={refs.dailyFine}
          type="won"
          label="하루 벌금"
          name="dailyFine"
          value={values.dailyFine}
          onValueChange={(value) => change('dailyFine', value)}
          error={errors.dailyFine}
          helper="1원 이상"
        />
        <Input
          ref={refs.fineCap}
          type="won"
          label="벌금 상한 (선택)"
          name="fineCap"
          value={values.fineCap}
          onValueChange={(value) => change('fineCap', value)}
          error={errors.fineCap}
          helper="비워 두면 상한 없이 쌓여요. 입력하면 하루 벌금 이상이어야 해요."
          placeholder="상한 없음"
        />
      </TwoColumns>
      <Alert tone="info">만든 뒤에는 목표, 기간, 벌금을 바꿀 수 없어요.</Alert>
      {mutation.isError && <Alert key={mutation.submittedAt}>{mutation.error.message}</Alert>}
      <div className="flex gap-2">
        <Button variant="secondary" className="min-w-0 flex-1" onClick={onCancel}>
          취소
        </Button>
        <Button type="submit" className="min-w-0 flex-1" loading={mutation.isPending}>
          만들기
        </Button>
      </div>
    </form>
  )
}

// grid-cols-1(minmax(0, 1fr))을 꼭 둔다. 열을 정하지 않으면 Safari·Firefox에서 금액 입력 칸이 제 기본 폭만큼 열을 넓혀
// 폰 폭(360px)에서 카드 밖으로 넘친다.
function TwoColumns({ children }: { children: ReactNode }) {
  return <div className="grid grid-cols-1 gap-4 md:grid-cols-2">{children}</div>
}

// ---------- 만든 직후 안내 ----------

function CreatedCard({ group }: { group: GroupDetail }) {
  const titleRef = useRef<HTMLHeadingElement>(null)

  // 폼이 사라지므로 포커스를 안내 제목으로 옮겨 화면 낭독기가 결과를 읽게 한다.
  useEffect(() => {
    titleRef.current?.focus()
  }, [])

  const summary = [
    group.goal,
    formatPeriod(group.startDate, group.endDate),
    `하루 ${formatWon(group.dailyFine)}원`,
    group.fineCap === null ? '상한 없음' : `상한 ${formatWon(group.fineCap)}원`,
  ].join(' · ')

  return (
    <section aria-labelledby="created-group-title" className={CARD}>
      <div className="flex flex-col gap-1">
        <h2
          id="created-group-title"
          ref={titleRef}
          tabIndex={-1}
          className="rounded-lg text-lg font-bold text-ink"
        >
          그룹을 만들었어요
        </h2>
        <p className="text-sm text-ink-sub">
          친구에게 초대 코드를 알려 주세요. 코드를 입력하면 바로 참여할 수 있어요.
        </p>
      </div>
      <InviteCode code={group.inviteCode} />
      <p className="text-sm break-words text-ink-sub">{summary}</p>
      <Link
        to={`/g/${group.id}`}
        className="inline-flex h-13 w-full items-center justify-center rounded-full bg-accent px-6 text-base font-bold text-ink-inverse active:bg-accent-pressed"
      >
        그룹으로 가기
      </Link>
    </section>
  )
}

// ---------- 초대 코드로 참여 ----------

function JoinCard({ onJoined }: { onJoined: (group: GroupDetail) => void }) {
  const navigate = useNavigate()
  const [code, setCode] = useState('')
  const [error, setError] = useState<string>()
  const inputRef = useRef<HTMLInputElement>(null)

  const mutation = useMutation({
    mutationFn: joinGroup,
    onSuccess: (group) => {
      onJoined(group)
      navigate(`/g/${group.id}`)
    },
  })

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (mutation.isPending) return
    if (code.trim() === '') {
      setError('초대 코드를 입력해 주세요.')
      inputRef.current?.focus()
      return
    }
    // 공백·대소문자는 서버가 정리하므로 입력한 그대로 보낸다.
    mutation.mutate({ inviteCode: code })
  }

  return (
    <form noValidate onSubmit={handleSubmit} aria-labelledby="join-group-title" className={CARD}>
      <h2 id="join-group-title" className="text-lg font-bold text-ink">
        초대 코드로 참여
      </h2>
      {mutation.isError && <Alert key={mutation.submittedAt}>{mutation.error.message}</Alert>}
      <div className="flex flex-col gap-4 md:flex-row md:items-end md:gap-3">
        <Input
          ref={inputRef}
          label="초대 코드"
          name="inviteCode"
          value={code}
          onValueChange={(value) => {
            setCode(value)
            setError(undefined)
          }}
          error={error}
          placeholder="8자리 코드"
          autoComplete="off"
          autoCapitalize="characters"
          autoCorrect="off"
          spellCheck={false}
          className="md:flex-1"
        />
        <Button
          type="submit"
          variant="secondary"
          className={`w-full md:w-auto ${error ? 'md:mb-6' : ''}`}
          loading={mutation.isPending}
        >
          참여하기
        </Button>
      </div>
    </form>
  )
}
