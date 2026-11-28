// 방장의 인증 반려 확인 창(Figma Dialog 7:357 Tone=Danger, 화면 10:1169). 폰 화면의 친구 사진 카드와
// 현황판의 사진 크게 보기가 함께 쓴다.
// - 누구의 언제 인증인지, 반려하면 어떻게 되는지(오늘이면 그 사람이 자정 전까지 다시 올릴 수 있고 안 올리면 벌금,
//   지난 날짜면 바로 벌금) 알려 주고 "취소" / "반려하기"(빨강)를 둔다.
// - 반려 요청 중에는 "반려하기"가 처리 중이 되어 두 번 보내지지 않는다.
// - 성공하면 그 그룹의 조회(today, board)를 다시 불러오고 onRejected를 부른다. 실시간 알림을 기다리지 않는다.
// - 실패하면 서버 message를 창 안에 Alert로 보여 준다(권한 없음 403, 본인 인증·기간 밖·이미 반려됨 409 등).
//   403·404·409는 화면이 서버 상태와 어긋난 것이므로 그룹 조회도 다시 불러온다.
import { useMutation, useQueryClient } from '@tanstack/react-query'
import { ApiError } from '../api/client'
import { groupQueryKey } from '../api/groups'
import { rejectCertification } from '../api/today'
import type { Certification, DateString } from '../api/types'
import { formatKoreanDate } from '../lib/format'
import { ConfirmDialog } from './ConfirmDialog'

export interface RejectTarget {
  certificationId: number
  /** 사진을 올린 사람 */
  displayName: string
  /** 인증한 날짜 */
  date: DateString
}

interface RejectDialogProps {
  groupId: number
  target: RejectTarget
  /** 오늘 날짜(Today.date, Board.today). 인증 날짜가 오늘이면 다시 올릴 수 있다고 안내한다. */
  today: DateString
  onCancel: () => void
  onRejected: (certification: Certification) => void
}

export function RejectDialog({ groupId, target, today, onCancel, onRejected }: RejectDialogProps) {
  const queryClient = useQueryClient()
  const mutation = useMutation({
    mutationFn: () => rejectCertification(target.certificationId),
    onSuccess: (certification) => {
      void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      onRejected(certification)
    },
    onError: (error) => {
      if (error instanceof ApiError && [403, 404, 409].includes(error.status)) {
        void queryClient.invalidateQueries({ queryKey: groupQueryKey(groupId) })
      }
    },
  })

  const { displayName } = target
  const isToday = target.date === today
  const when = isToday ? `오늘(${formatKoreanDate(target.date)})` : formatKoreanDate(target.date)

  return (
    <ConfirmDialog
      tone="danger"
      title="이 인증을 반려할까요?"
      description={
        <>
          <p>
            {displayName}님의 {when} 인증이 인정 안 함으로 바뀌고 되돌릴 수 없어요.
          </p>
          <p className="mt-2">
            {isToday
              ? `${displayName}님은 오늘 자정 전까지 다시 올릴 수 있고, 다시 올리지 않으면 그날 벌금이 붙어요.`
              : `지난 날짜라 다시 올릴 수 없어서 그날 벌금이 바로 붙어요. 면제가 승인된 날이면 벌금 없이 면제로 남아요.`}
          </p>
        </>
      }
      confirmLabel="반려하기"
      confirmLoadingLabel="반려하는 중"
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
