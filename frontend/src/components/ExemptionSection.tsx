// 오늘 인증 화면의 사정 면제(US8). Figma 34:4014(사정 면제 카드), 34:4624(면제 신청 폼), 34:4836(방장 · 면제 대기 목록),
// 34:5784·34:6077(승인·거절 확인 창), v3/ExemptionRow(30:534), v3/Badge(30:254 대기·승인·거절).
// 화면 순서(Figma 34:4836): [면제 대기 목록(방장만)] → [사정 면제 카드]. 둘 다 친구들의 오늘 사진 아래에 둔다.
//
// 사정 면제 카드
// - 제목 + 안내(방장이면 "방장의 신청은 승인 없이 바로 면제로 처리돼요.") + "면제 신청" 버튼(보조, 큰 것, 폭 가득).
// - 버튼을 누르면 버튼 자리에 폼이 열린다: 면제받을 날짜(Input Date, 오늘 ~ 그룹 종료일), 사유(Input Text, 100자),
//   "취소" / "신청하기"(반반). 열리면 날짜 칸으로, 닫히면 "면제 신청" 버튼으로 포커스를 옮긴다.
// - 그 아래 내 신청 줄(ExemptionRow Actions=No): 이름 · 날짜 · 상태 배지, 사유. 서버가 준 순서 그대로.
// - 그룹 기간(ACTIVE)이 아니면 버튼 대신 안내(Alert Info)를 두고 내 신청 줄만 보여 준다(spec Edge Case: 기간이 끝난 그룹은
//   면제 신청을 더 할 수 없다. US8 시나리오 1: 기간 중인 그룹의 구성원이 신청한다).
//
// 면제 대기 목록(방장만)
// - GET exemptions는 방장에게 그룹 전체를 주므로 membershipId로 내 신청과 남의 신청을 가르고, 남의 PENDING만 보여 준다.
// - 줄마다 "거절" / "승인"(ExemptionRow Actions=Yes). 누르면 확인 창(ConfirmDialog)을 먼저 띄운다(사장님 요청).
//   승인은 파랑 "승인하기"(Tone=Default), 거절은 빨강 "거절하기"(Tone=Danger). 취소하면 아무 일도 없다.
// - 처리하면 창을 닫고 그 줄은 사라지며, 포커스는 다음 줄(없으면 이전 줄, 그것도 없으면 목록 제목)로 옮긴다.
//   결과는 role="status"로 알린다. 방장 본인의 신청과 구성원의 "신청하기"에는 확인 창이 없다.
// - 기간 중과 정리 기간(종료 다음 날)에는 대기가 없어도 목록을 두고 빈 상태를 보여 준다. 그 밖에는 대기가 있을 때만 둔다.
//
// 신청·승인·거절 뒤에는 그 그룹의 조회(today, board, exemptions)를 다시 불러온다. 실시간 알림을 기다리지 않는다.
// 서버 오류는 서버 message를 그대로 Alert로 보여 준다. 면제는 "반려"가 아니라 "거절"이라고 쓴다.
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query'
import { useEffect, useId, useRef, useState, type FormEvent, type ReactNode } from 'react'
import { flushSync } from 'react-dom'
import { ApiError } from '../api/client'
import { approveExemption, createExemption, exemptionsQueryKey, fetchExemptions, rejectExemption } from '../api/exemptions'
import { groupQueryKey } from '../api/groups'
import type { DateString, Exemption, GroupPhase, Role } from '../api/types'
import { formatKoreanDate } from '../lib/format'
import { Alert } from './Alert'
import { ExemptionStatusBadge, RoleBadge } from './Badge'
import { Button } from './Button'
import { CARD } from './cardStyle'
import { ConfirmDialog } from './ConfirmDialog'
import { EmptyState } from './EmptyState'
import { Input } from './Input'
import { Spinner } from './Spinner'

/** 사유 최대 길이(ExemptionRow 설명 "사유(최대 100자)") */
const REASON_MAX = 100

interface ExemptionSectionProps {
  groupId: number
  /** 오늘 날짜(Today.date). 서버의 날짜를 따른다. */
  today: DateString
  phase: GroupPhase
  /** 내 membershipId(Today.my.membershipId) */
  myMembershipId: number
  /** 내 역할(GroupDetail.myRole). 그룹 정보를 아직 못 받았으면 null이고, 그동안은 구성원 화면으로 보인다. */
  myRole: Role | null
  /** 그룹 종료일(GroupDetail.endDate). 모르면 날짜 칸의 최댓값 없이 서버 판단에 맡긴다. */
  endDate: DateString | null
}

export function ExemptionSection({ groupId, today, phase, myMembershipId, myRole, endDate }: ExemptionSectionProps) {
  const exemptions = useQuery({
    queryKey: exemptionsQueryKey(groupId),
    queryFn: ({ signal }) => fetchExemptions(groupId, signal),
    // 다른 화면에 있는 동안에는 실시간 알림을 받지 못했으므로 들어올 때마다 다시 불러온다(오늘 화면과 같다).
    refetchOnMount: 'always',
  })
  const isOwner = myRole === 'OWNER'
  const all = exemptions.data ?? []
  const mine = all.filter((exemption) => exemption.membershipId === myMembershipId)
  const pending = isOwner
    ? all.filter((exemption) => exemption.membershipId !== myMembershipId && exemption.status === 'PENDING')
    : []
  const showPending =
    isOwner && exemptions.data !== undefined && (phase === 'ACTIVE' || phase === 'GRACE' || pending.length > 0)

  return (
    <>
      {showPending && <PendingList groupId={groupId} pending={pending} />}
      <ExemptionCard
        groupId={groupId}
        today={today}
        phase={phase}
        isOwner={isOwner}
        endDate={endDate}
        list={
          exemptions.isPending ? (
            <p role="status" className="flex items-center gap-2 text-sm text-ink-sub">
              <Spinner size={16} className="text-ink" />
              면제 신청을 불러오는 중
            </p>
          ) : exemptions.isError && exemptions.data === undefined ? (
            <div className="flex flex-col items-start gap-3">
              <Alert>{exemptions.error.message}</Alert>
              <Button
                variant="secondary"
                size="small"
                loading={exemptions.isFetching}
                onClick={() => void exemptions.refetch()}
              >
                다시 시도
              </Button>
            </div>
          ) : mine.length > 0 ? (
            <ul aria-label="내 면제 신청" className="flex flex-col gap-3">
              {mine.map((exemption) => (
                <li key={exemption.id}>
                  <ExemptionRow exemption={exemption} />
                </li>
              ))}
            </ul>
          ) : null
        }
      />
    </>
  )
}

// ---------- 사정 면제 카드 ----------

const PERIOD_NOTICE: Record<Exclude<GroupPhase, 'ACTIVE'>, string> = {
  UPCOMING: '그룹 기간이 시작되면 면제를 신청할 수 있어요.',
  GRACE: '그룹 기간이 끝나서 이제 면제를 신청할 수 없어요.',
  CLOSED: '그룹 기간이 끝나서 이제 면제를 신청할 수 없어요.',
}

function ExemptionCard({
  groupId,
  today,
  phase,
  isOwner,
  endDate,
  list,
}: {
  groupId: number
  today: DateString
  phase: GroupPhase
  isOwner: boolean
  endDate: DateString | null
  list: ReactNode
}) {
  const titleId = useId()
  const [open, setOpen] = useState(false)
  const [announcement, setAnnouncement] = useState('')
  const openerRef = useRef<HTMLButtonElement>(null)

  /** 폼을 닫고 "면제 신청" 버튼으로 포커스를 돌려준다. 버튼을 먼저 그려 두고 옮긴다. */
  function close(message = '') {
    flushSync(() => {
      setOpen(false)
      setAnnouncement(message)
    })
    openerRef.current?.focus()
  }

  const canApply = phase === 'ACTIVE'
  const description = !canApply
    ? null
    : isOwner
      ? '방장의 신청은 승인 없이 바로 면제로 처리돼요.'
      : '아프거나 일이 있는 날은 사유를 적어 방장에게 면제를 신청할 수 있어요.'

  return (
    <section aria-labelledby={titleId} className={CARD}>
      <div className="flex flex-col gap-1">
        <h2 id={titleId} className="text-card-title font-medium text-ink">
          사정 면제
        </h2>
        {description && <p className="text-sm text-ink-sub">{description}</p>}
      </div>
      {!canApply ? (
        <Alert tone="info">{PERIOD_NOTICE[phase as Exclude<GroupPhase, 'ACTIVE'>]}</Alert>
      ) : open ? (
        <ExemptionForm
          groupId={groupId}
          today={today}
          endDate={endDate}
          onCancel={() => close()}
          onCreated={(exemption) =>
            close(
              exemption.status === 'APPROVED'
                ? `${formatKoreanDate(exemption.date)} 면제를 신청했고 바로 면제로 처리됐어요.`
                : `${formatKoreanDate(exemption.date)} 면제를 신청했어요. 방장이 승인하면 그날은 벌금이 붙지 않아요.`,
            )
          }
        />
      ) : (
        <Button
          ref={openerRef}
          variant="secondary"
          className="w-full"
          onClick={() => {
            setAnnouncement('')
            setOpen(true)
          }}
        >
          면제 신청
        </Button>
      )}
      {list}
      <p role="status" className="sr-only">
        {announcement}
      </p>
    </section>
  )
}

type FormField = 'date' | 'reason'

/** 화면에서 먼저 막는 규칙. 최종 판단은 서버가 한다(지난 날짜 400, 중복·인증한 날·기간 밖 409). */
function validate(date: string, reason: string, today: DateString, endDate: DateString | null) {
  const errors: Partial<Record<FormField, string>> = {}
  if (date === '') errors.date = '면제받을 날짜를 골라 주세요.'
  else if (date < today) errors.date = '지난 날짜는 신청할 수 없어요.'
  else if (endDate !== null && date > endDate) {
    errors.date = `그룹 종료일(${formatKoreanDate(endDate)})까지만 신청할 수 있어요.`
  }
  if (reason.trim() === '') errors.reason = '사유를 입력해 주세요.'
  else if (reason.length > REASON_MAX) errors.reason = `사유는 ${REASON_MAX}자 이하로 입력해 주세요.`
  return errors
}

function ExemptionForm({
  groupId,
  today,
  endDate,
  onCancel,
  onCreated,
}: {
  groupId: number
  today: DateString
  endDate: DateString | null
  onCancel: () => void
  onCreated: (exemption: Exemption) => void
}) {
  const queryClient = useQueryClient()
  const [date, setDate] = useState<string>(today)
  const [reason, setReason] = useState('')
  const [errors, setErrors] = useState<Partial<Record<FormField, string>>>({})
  const dateRef = useRef<HTMLInputElement>(null)
  const reasonRef = useRef<HTMLInputElement>(null)

  // 폼이 열리면 첫 칸(날짜)으로 포커스를 옮긴다.
  useEffect(() => {
    dateRef.current?.focus()
  }, [])

  const mutation = useMutation({
    mutationFn: () => createExemption(groupId, { date, reason: reason.trim() }),
    onSuccess: (created) => {
      // 서버 목록을 다시 받기 전에 새 신청을 바로 보여 준다(자리는 다시 받으면 서버 순서로 바뀐다).
      queryClient.setQueryData<Exemption[]>(exemptionsQueryKey(groupId), (old) =>
        old ? [...old.filter((item) => item.id !== created.id), created] : old,
      )
      void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      onCreated(created)
    },
    onError: (error) => {
      // 중복·인증한 날 등(409)은 화면이 서버 상태와 어긋난 것이므로 다시 불러온다.
      if (error instanceof ApiError && [403, 404, 409].includes(error.status)) {
        void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      }
    },
  })

  function handleSubmit(event: FormEvent<HTMLFormElement>) {
    event.preventDefault()
    if (mutation.isPending) return
    const next = validate(date, reason, today, endDate)
    setErrors(next)
    if (next.date) {
      dateRef.current?.focus()
      return
    }
    if (next.reason) {
      reasonRef.current?.focus()
      return
    }
    mutation.mutate()
  }

  return (
    <form noValidate onSubmit={handleSubmit} aria-label="면제 신청" className="flex flex-col gap-4">
      <Input
        ref={dateRef}
        type="date"
        label="면제받을 날짜"
        name="date"
        value={date}
        onValueChange={(value) => {
          setDate(value)
          setErrors((prev) => ({ ...prev, date: undefined }))
        }}
        error={errors.date}
        helper="오늘 또는 앞으로의 날짜만 신청할 수 있어요."
        min={today}
        max={endDate ?? undefined}
        required
      />
      <Input
        ref={reasonRef}
        label="사유"
        name="reason"
        value={reason}
        onValueChange={(value) => {
          setReason(value)
          setErrors((prev) => ({ ...prev, reason: undefined }))
        }}
        error={errors.reason}
        helper={`${REASON_MAX}자까지 (${reason.length}/${REASON_MAX})`}
        placeholder="예: 병원 진료가 있어요."
        maxLength={REASON_MAX}
        autoComplete="off"
        required
      />
      {mutation.isError && <Alert key={mutation.submittedAt}>{mutation.error.message}</Alert>}
      <div className="flex gap-2">
        <Button variant="secondary" className="min-w-0 flex-1" disabled={mutation.isPending} onClick={onCancel}>
          취소
        </Button>
        <Button type="submit" className="min-w-0 flex-1" loading={mutation.isPending} loadingLabel="신청하는 중">
          신청하기
        </Button>
      </div>
    </form>
  )
}

// ---------- 면제 대기 목록(방장) ----------

type Decision = 'approve' | 'reject'

const DECISION_WORD: Record<Decision, string> = { approve: '승인', reject: '거절' }

function PendingList({ groupId, pending }: { groupId: number; pending: Exemption[] }) {
  const titleId = useId()
  const titleRef = useRef<HTMLHeadingElement>(null)
  const listRef = useRef<HTMLUListElement>(null)
  const [announcement, setAnnouncement] = useState('')
  // 확인 창을 연 신청과 결정
  const [confirming, setConfirming] = useState<{ exemption: Exemption; decision: Decision } | null>(null)
  // 처리한 뒤(그 줄이 사라진 뒤) 포커스를 옮길 줄. null이면 목록 제목.
  const focusRequest = useRef<{ target: number | null } | null>(null)
  // 포커스가 이 목록 안(확인 창 포함)에 있었는지. 포커스가 있던 줄이 사라졌을 때 제목으로 옮기는 데 쓴다.
  const focusWithin = useRef(false)

  function handleDecided(exemption: Exemption, decision: Decision) {
    const index = pending.findIndex((item) => item.id === exemption.id)
    const neighbor = pending[index + 1] ?? pending[index - 1] ?? null
    focusRequest.current = { target: neighbor?.id ?? null }
    setAnnouncement(
      `${exemption.displayName}님의 ${formatKoreanDate(exemption.date)} 면제 신청을 ${DECISION_WORD[decision]}했어요.`,
    )
    setConfirming(null)
  }

  const pendingIds = pending.map((item) => item.id).join(',')

  // 확인 창이 닫힌 뒤(창의 정리가 누른 버튼으로 포커스를 돌려준 뒤) 포커스를 옮긴다.
  // 처리에 성공했으면 이웃 줄로(없으면 목록 제목으로) 옮긴다.
  useEffect(() => {
    if (confirming !== null) return
    const request = focusRequest.current
    if (request) {
      focusRequest.current = null
      const row =
        request.target !== null
          ? listRef.current?.querySelector<HTMLElement>(`[data-exemption-id="${request.target}"]`)
          : null
      ;(row ?? titleRef.current)?.focus()
      return
    }
    // 실시간 갱신 등으로 포커스가 있던 줄(또는 창을 연 버튼)이 사라져 포커스가 문서 맨 앞으로 갔으면 목록 제목으로 옮긴다.
    const active = document.activeElement
    if (focusWithin.current && (active === null || active === document.body)) titleRef.current?.focus()
  }, [pendingIds, confirming])

  return (
    <section
      aria-labelledby={titleId}
      className="flex w-full flex-col gap-3"
      onFocus={() => {
        focusWithin.current = true
      }}
      onBlur={(event) => {
        if (!event.currentTarget.contains(event.relatedTarget as Node | null) && event.relatedTarget !== null) {
          focusWithin.current = false
        }
      }}
    >
      <div className="flex items-center gap-2">
        <h2 id={titleId} ref={titleRef} tabIndex={-1} className="min-w-0 flex-1 rounded-lg text-card-title font-medium text-ink">
          면제 대기 목록
        </h2>
        <RoleBadge role="OWNER" />
      </div>
      <p className="text-sm text-ink-sub">방장에게만 보여요. 승인하면 그날은 벌금이 붙지 않아요.</p>
      <div className={`${CARD} gap-3`}>
        {pending.length === 0 ? (
          <EmptyState
            titleAs="p"
            title="대기 중인 면제 신청이 없어요"
            description="구성원이 면제를 신청하면 여기에 보여요."
          />
        ) : (
          <ul ref={listRef} className="flex flex-col gap-3">
            {pending.map((exemption) => {
              const who = `${exemption.displayName}님의 ${formatKoreanDate(exemption.date)} 면제 신청`
              return (
                <li key={exemption.id}>
                  <ExemptionRow exemption={exemption} focusable>
                    <div className="flex gap-2">
                      <Button
                        variant="secondary"
                        size="small"
                        className="min-w-0 flex-1"
                        aria-label={`${who} 거절`}
                        aria-haspopup="dialog"
                        onClick={() => setConfirming({ exemption, decision: 'reject' })}
                      >
                        거절
                      </Button>
                      <Button
                        size="small"
                        className="min-w-0 flex-1"
                        aria-label={`${who} 승인`}
                        aria-haspopup="dialog"
                        onClick={() => setConfirming({ exemption, decision: 'approve' })}
                      >
                        승인
                      </Button>
                    </div>
                  </ExemptionRow>
                </li>
              )
            })}
          </ul>
        )}
      </div>
      <p role="status" className="sr-only">
        {announcement}
      </p>
      {confirming && (
        <DecisionDialog
          key={`${confirming.exemption.id}-${confirming.decision}`}
          groupId={groupId}
          exemption={confirming.exemption}
          decision={confirming.decision}
          onCancel={() => setConfirming(null)}
          onDecided={() => handleDecided(confirming.exemption, confirming.decision)}
        />
      )}
    </section>
  )
}

/**
 * 방장의 승인·거절 확인 창(ConfirmDialog = Figma Dialog 7:357). 승인은 Tone=Default(파랑 "승인하기"),
 * 거절은 Tone=Danger(빨강 "거절하기"). 처리 중·오류·다시 불러오기는 인증 반려 확인 창(RejectDialog)과 같다.
 * 이 창은 Figma에 없어 문구는 spec US8 시나리오 2·3·5, FR-034·036을 따라 이 화면에서 정했다.
 */
function DecisionDialog({
  groupId,
  exemption,
  decision,
  onCancel,
  onDecided,
}: {
  groupId: number
  exemption: Exemption
  decision: Decision
  onCancel: () => void
  onDecided: () => void
}) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => (decision === 'approve' ? approveExemption(exemption.id) : rejectExemption(exemption.id)),
    onSuccess: (updated) => {
      // 바로 목록에서 빼고(상태가 PENDING이 아니게 된다) 서버에서도 다시 불러온다.
      queryClient.setQueryData<Exemption[]>(exemptionsQueryKey(groupId), (old) =>
        old?.map((item) => (item.id === updated.id ? updated : item)),
      )
      void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      onDecided()
    },
    onError: (error) => {
      // 권한 없음·처리 기간 밖·이미 처리됨 등은 서버 상태와 어긋난 것이므로 다시 불러온다.
      if (error instanceof ApiError && [403, 404, 409].includes(error.status)) {
        void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      }
    },
  })

  const { displayName } = exemption
  const approve = decision === 'approve'

  return (
    <ConfirmDialog
      tone={approve ? 'default' : 'danger'}
      title={approve ? '이 면제 신청을 승인할까요?' : '이 면제 신청을 거절할까요?'}
      description={
        <>
          <p>
            {displayName}님의 {formatKoreanDate(exemption.date)} 면제 신청이에요.
          </p>
          <p className="mt-2 break-words">사유: {exemption.reason}</p>
          <p className="mt-2">
            {approve
              ? '승인하면 그날은 인증하지 않아도 벌금이 붙지 않고, 이미 붙은 벌금은 취소돼요. 승인은 되돌릴 수 없어요.'
              : `거절하면 그날은 평소처럼 인증이 필요해요. ${displayName}님은 같은 날짜로 다시 신청할 수 있어요.`}
          </p>
        </>
      }
      confirmLabel={approve ? '승인하기' : '거절하기'}
      confirmLoadingLabel={approve ? '승인하는 중' : '거절하는 중'}
      pending={mutation.isPending}
      error={mutation.isError ? mutation.error.message : null}
      errorKey={mutation.submittedAt}
      onConfirm={() => {
        if (!mutation.isPending) mutation.mutate()
      }}
      onCancel={onCancel}
    />
  )
}

// ---------- 신청 줄 ----------

/**
 * Figma v3/ExemptionRow(30:534). bg/page 바탕, 둥글기 16px, 안쪽 16px, 항목 간격 12px.
 * 머리 줄: 이름(굵게) · 날짜 · 상태 배지. 그 아래 사유. children으로 방장의 승인·거절 버튼을 붙인다(Actions=Yes).
 * 이름은 12자까지다. 자르지 않고, 한 줄에 다 들어가지 않으면 날짜와 배지가 다음 줄로 내려간다.
 */
function ExemptionRow({
  exemption,
  focusable = false,
  children,
}: {
  exemption: Exemption
  /** 처리 뒤 포커스를 받을 수 있게 한다(tabIndex=-1: Tab 순서에는 들지 않는다). */
  focusable?: boolean
  children?: ReactNode
}) {
  return (
    <div
      data-exemption-id={exemption.id}
      tabIndex={focusable ? -1 : undefined}
      className="flex flex-col gap-3 rounded-2xl bg-page p-4"
    >
      <div className="flex flex-wrap items-center gap-x-2 gap-y-1">
        <p className="min-w-0 text-sm font-bold [overflow-wrap:anywhere] text-ink">{exemption.displayName}</p>
        <p className="flex min-w-fit flex-1 items-center justify-between gap-2">
          <span className="text-sm whitespace-nowrap text-ink-sub">{formatKoreanDate(exemption.date)}</span>
          <ExemptionStatusBadge status={exemption.status} />
        </p>
      </div>
      <p className="text-sm break-words text-ink">{exemption.reason}</p>
      {children}
    </div>
  )
}
