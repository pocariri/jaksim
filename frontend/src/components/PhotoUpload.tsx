// Figma PhotoUpload(7:266). 폰 화면의 "오늘 인증" 카드.
// State
// - Empty(올리기 전, canUpload): 안내 + "사진 올리기" 버튼(실제 input type=file에 이름표를 연결)
// - Uploading(올리는 중): 사진 자리에 32px 돌림 기호 + "올리는 중…", 버튼은 처리 중
// - Done(올린 뒤): 내 사진 + "오후 2:31에 올렸어요". 다시 올릴 수 없다
// - Rejected(오늘 인증이 반려됐고 다시 올릴 수 있음: rejectedToday가 있고 canUpload): "반려" 배지 + 반려 안내(Alert Warning)
//   + "다시 올리기" 버튼. 다시 올리는 흐름(줄이기, 올리는 중, 오류)은 Empty와 같다.
// 그룹 기간이 아닐 때는 이 카드 대신 화면이 Alert(Info)를 보여 준다(GroupPhonePage).
//
// 고른 사진은 resizeImage로 긴 변 1600px 이하 JPEG로 줄인 뒤 'photo' 필드로 올린다.
// 서버 오류(형식 400, 크기 413, 기간 아님·이미 인증함 409)는 서버 message를 그대로 Alert로 보여 준다.
// 올리는 중·올린 뒤·반려 안내는 role="status"로, 오류는 role="alert"로 화면 낭독기에 알린다.
// (반려 안내는 화면을 연 채 실시간 알림으로 반려가 반영될 때 읽힌다.)
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { useId, useRef, type ChangeEvent, type MouseEvent } from 'react'
import { ApiError } from '../api/client'
import { todayQueryKey, uploadCertification } from '../api/today'
import type { Certification, Rejection, Today, TodayEntry } from '../api/types'
import { formatKoreanDate, formatTime } from '../lib/format'
import { resizeImage } from '../lib/resizeImage'
import { Alert } from './Alert'
import { DayStatusBadge } from './Badge'
import { CARD } from './cardStyle'
import { CertificationPhoto } from './CertificationPhoto'
import { Icon } from './Icon'
import { Spinner } from './Spinner'

interface PhotoUploadProps {
  groupId: number
  /** 오늘 날짜(Today.date) */
  date: string
  my: TodayEntry
  canUpload: boolean
  /** 오늘 날짜의 반려(Today.myRejections 가운데 date가 오늘인 것). 없으면 null. */
  rejectedToday: Rejection | null
}

const REJECTED_NOTICE = '방장이 오늘 인증을 반려했어요. 자정 전까지 다시 올릴 수 있어요.'

/** 올린 결과를 오늘 화면 데이터에 바로 넣는다. 서버에서도 다시 불러온다. */
function applyCertification(today: Today | undefined, certification: Certification): Today | undefined {
  if (!today) return today
  return {
    ...today,
    canUpload: false,
    my: { ...today.my, status: 'CERTIFIED', certification },
  }
}

export function PhotoUpload({ groupId, date, my, canUpload, rejectedToday }: PhotoUploadProps) {
  const queryClient = useQueryClient()
  const inputId = useId()
  const hintId = useId()
  const noticeId = useId()
  const titleRef = useRef<HTMLHeadingElement>(null)

  const mutation = useMutation({
    mutationFn: async (file: File) => uploadCertification(groupId, await resizeImage(file)),
    onSuccess: (certification) => {
      queryClient.setQueryData<Today>(todayQueryKey(groupId), (old) => applyCertification(old, certification))
      void queryClient.invalidateQueries({ queryKey: todayQueryKey(groupId) })
      // 파일 고르기 버튼이 사라지므로 포커스를 카드 제목으로 옮긴다.
      titleRef.current?.focus()
    },
    onError: (error) => {
      // 이미 인증함·기간 아님(409)은 화면이 서버 상태와 어긋난 것이므로 다시 불러온다.
      if (error instanceof ApiError && error.status === 409) {
        void queryClient.invalidateQueries({ queryKey: todayQueryKey(groupId) })
      }
    },
  })

  const certification = my.certification ?? null
  const uploading = mutation.isPending
  // Rejected 모양: 오늘 인증이 반려됐고 아직 다시 올리지 않았으며 올릴 수 있을 때
  const rejected = !certification && canUpload && rejectedToday !== null

  function handleChange(event: ChangeEvent<HTMLInputElement>) {
    const input = event.currentTarget
    const file = input.files?.[0]
    // 같은 파일을 다시 골라도 change가 일어나도록 비운다.
    input.value = ''
    if (!file || mutation.isPending) return
    mutation.mutate(file)
  }

  // 올리는 중에는 disabled 대신 클릭만 막아 키보드 포커스를 잃지 않게 한다.
  function handleInputClick(event: MouseEvent<HTMLInputElement>) {
    if (uploading) event.preventDefault()
  }

  const badgeStatus = rejected ? 'REJECTED' : my.status === 'FUTURE' ? null : my.status
  const status = uploading
    ? '사진을 올리는 중이에요.'
    : mutation.isSuccess && certification
      ? '사진을 올렸어요. 오늘 인증을 마쳤어요.'
      : rejected
        ? REJECTED_NOTICE
        : ''

  // 409를 받아 다시 불러온 뒤 Done 등으로 바뀌어도 서버 문장은 남겨 둔다.
  const errorAlert = mutation.isError && <Alert key={mutation.submittedAt}>{mutation.error.message}</Alert>

  let body
  if (certification) {
    const time = formatTime(certification.uploadedAt)
    body = (
      <>
        <CertificationPhoto
          src={certification.photoUrl}
          alt={`내 오늘(${formatKoreanDate(date)}) 인증 사진`}
          className="h-54 rounded-xl"
        />
        <p className="flex items-center gap-1 text-sm font-medium text-ink-sub">
          <Icon name="check" size={16} className="text-success" />
          {time ? `${time}에 올렸어요` : '올렸어요'}
        </p>
        {errorAlert}
      </>
    )
  } else if (canUpload) {
    body = (
      <>
        {uploading ? (
          <div className="flex h-54 w-full flex-col items-center justify-center gap-2 rounded-xl bg-neutral">
            <Spinner size={32} className="text-ink-sub" />
            <p className="text-sm font-medium text-ink-sub">올리는 중…</p>
          </div>
        ) : rejected ? (
          <>
            {/* Figma PhotoUpload State=Rejected: 안내 문장만 보이고 받는 형식은 화면 낭독기에만 알린다. */}
            <div id={noticeId} className="w-full">
              <Alert tone="warning">{REJECTED_NOTICE}</Alert>
            </div>
            <p id={hintId} className="sr-only">
              JPEG · PNG · WebP, 10MB 이하
            </p>
          </>
        ) : (
          <div className="flex w-full flex-col items-center gap-2 rounded-2xl border border-dashed border-line-strong bg-subtle px-4 py-8 text-center">
            <Icon name="camera" size={32} className="text-accent" />
            <p className="text-base font-medium text-ink">오늘 인증 사진을 올려 주세요</p>
            <p id={hintId} className="text-xs text-ink-mute">
              JPEG · PNG · WebP, 10MB 이하
            </p>
          </div>
        )}
        {errorAlert}
        <div className="flex w-full">
          {/* 실제 파일 입력. 화면에서는 숨기고 바로 뒤의 이름표를 버튼 모양으로 보여 준다.
              capture를 주지 않아 폰에서 카메라와 사진첩 가운데 고를 수 있다. */}
          <input
            id={inputId}
            type="file"
            accept="image/*"
            className="peer sr-only"
            aria-describedby={uploading ? undefined : rejected ? `${noticeId} ${hintId}` : hintId}
            aria-disabled={uploading || undefined}
            onClick={handleInputClick}
            onChange={handleChange}
          />
          <label
            htmlFor={inputId}
            aria-busy={uploading || undefined}
            className={`inline-flex h-13 w-full items-center justify-center gap-2 rounded-full bg-accent px-6 text-base font-bold whitespace-nowrap text-ink-inverse peer-focus-visible:outline-2 peer-focus-visible:outline-offset-2 peer-focus-visible:outline-accent ${
              uploading ? 'cursor-progress' : 'cursor-pointer active:bg-accent-pressed'
            }`}
          >
            {uploading ? (
              <Spinner size={20} />
            ) : (
              <Icon name={rejected ? 'refresh' : 'camera'} size={20} />
            )}
            {uploading ? '올리는 중' : rejected ? '다시 올리기' : '사진 올리기'}
          </label>
        </div>
      </>
    )
  } else {
    // 기간 중인데 올릴 수 없는 날(면제 등). Figma에 없는 상태라 Alert(Info)로만 알린다.
    body = (
      <>
        <Alert tone="info">오늘은 사진을 올릴 수 없어요.</Alert>
        {errorAlert}
      </>
    )
  }

  return (
    <section aria-labelledby={`${inputId}-title`} className={CARD}>
      <div className="flex items-center justify-between gap-2">
        <h2 id={`${inputId}-title`} ref={titleRef} tabIndex={-1} className="rounded-lg text-lg font-bold text-ink">
          오늘 인증
        </h2>
        {badgeStatus && <DayStatusBadge status={badgeStatus} />}
      </div>
      {body}
      <p role="status" className="sr-only">
        {status}
      </p>
    </section>
  )
}
