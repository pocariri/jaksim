// 사진 크게 보기 창(Figma v7/PhotoViewer 50:611, 화면 69:8135 사진 크게 보기(방장)).
// 흰 바탕, 그림자 없음, 둥글기 28px, 안쪽 28px, 간격 16px, 폭 480px. 뒤에는 neutral/dark 50% 막을 깐다.
// 머리 줄: 검정 이니셜 동그라미 + 이름(18 Medium) + 상태 배지, 날짜(올린 시각이 있으면 '12월 1일 (화) · 오후 12:40'),
// 오른쪽 위 닫기(36px 원형, cell/future 바탕 + ✕).
// 사진 자리 424:300(cell/future 바탕, 둥글기 16px, 사진은 비율을 지킨다). 이름은 12자까지이고 자르지 않고 줄을 바꾼다.
// Viewer=Owner: canReject가 참일 때만 사진 아래에 "반려" 버튼(흰 면 + 1.5px 짙은 테두리, 높이 44px, 폭 가득).
// 누르면 이 창 위에 반려 확인 창(RejectDialog)이 뜨고, 반려에 성공하면 onRejected를 부른다(쓰는 쪽이 이 창을 닫는다).
//
// 접근성
// - role="dialog", aria-modal, 이름(제목)으로 창 이름을 단다.
// - 열리면 닫기 버튼으로 포커스를 옮긴다. Tab·Shift+Tab은 창 안에서만 돈다(창 뒤 화면은 inert).
// - Esc, 닫기 버튼, 창 바깥(막) 누르기로 닫는다. 닫으면 연 칸으로 포커스를 돌려준다(돌려주는 일은 쓰는 쪽이 한다).
// - 반려 확인 창이 떠 있는 동안 이 창도 inert가 되고, 확인 창을 취소하면 "반려" 버튼으로 포커스가 돌아온다.
// - 열려 있는 동안 창 뒤 화면은 스크롤되지 않는다.
import { useEffect, useRef, useState, type KeyboardEvent } from 'react'
import { createPortal } from 'react-dom'
import { certificationPhotoUrl } from '../api/board'
import type { DateString } from '../api/types'
import { formatKoreanDate, formatTime } from '../lib/format'
import { trapTab, useModalLayer } from '../lib/modalLayer'
import { Avatar } from './Avatar'
import { DayStatusBadge } from './Badge'
import { Button } from './Button'
import type { PhotoTarget } from './CalendarTable'
import { CertificationPhoto } from './CertificationPhoto'
import { Icon } from './Icon'
import { RejectDialog } from './RejectDialog'

interface PhotoModalProps {
  target: PhotoTarget
  groupId: number
  /** Board.today. 반려 확인 창의 안내(오늘이면 다시 올릴 수 있음)에 쓴다. */
  today: DateString
  /** 지금 보는 사람이 이 칸의 인증을 반려할 수 있는지(Board 칸의 canReject) */
  canReject: boolean
  onClose: () => void
  /** 반려에 성공했을 때 */
  onRejected: () => void
}

export function PhotoModal({ target, groupId, today, canReject, onClose, onRejected }: PhotoModalProps) {
  const layerRef = useRef<HTMLDivElement>(null)
  const dialogRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef<HTMLButtonElement>(null)
  const [confirming, setConfirming] = useState(false)

  // 창 뒤 화면: 스크롤을 막고, 키보드·화면 낭독기가 닿지 않게 inert로 둔다.
  useModalLayer(layerRef)

  // 열릴 때 닫기 버튼으로 포커스를 옮긴다. 반려 확인 창이 닫혔는데 "반려" 버튼이 그새 사라졌으면
  // (실시간 갱신으로 반려할 수 없게 되는 등) 포커스가 창 밖으로 빠지지 않게 닫기 버튼으로 옮긴다.
  useEffect(() => {
    if (confirming) return
    if (!dialogRef.current?.contains(document.activeElement)) closeRef.current?.focus()
  }, [confirming])

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape') {
      event.stopPropagation()
      onClose()
      return
    }
    trapTab(event, dialogRef.current)
  }

  const date = formatKoreanDate(target.date)
  // 서버가 아직 uploadedAt을 주지 않거나 읽을 수 없으면 ''이고, 날짜만 보여 준다.
  const time = target.uploadedAt ? formatTime(target.uploadedAt) : ''
  const statusLabel = target.status === 'CERTIFIED' ? '인증' : '반려된'

  return createPortal(
    <div
      ref={layerRef}
      className="fixed inset-0 z-50 flex items-center justify-center bg-scrim p-4"
      onClick={(event) => {
        if (event.target === event.currentTarget) onClose()
      }}
    >
      <div
        ref={dialogRef}
        role="dialog"
        aria-modal="true"
        aria-labelledby="photo-modal-title"
        aria-describedby="photo-modal-date"
        onKeyDown={handleKeyDown}
        className="flex max-h-full w-full max-w-120 flex-col gap-4 overflow-y-auto rounded-card bg-surface p-5 md:p-7"
      >
        <div className="flex items-center gap-3">
          <Avatar name={target.displayName} dark />
          <div className="flex min-w-0 flex-1 flex-col">
            <div className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
              <h2 id="photo-modal-title" className="min-w-0 text-card-title font-medium [overflow-wrap:anywhere] text-ink">
                {target.displayName}
              </h2>
              <DayStatusBadge status={target.status} />
            </div>
            <p id="photo-modal-date" className="text-sm text-ink-sub">
              {time ? `${date} · ${time}` : date}
            </p>
          </div>
          <button
            ref={closeRef}
            type="button"
            onClick={onClose}
            aria-label="사진 창 닫기"
            title="닫기"
            className="flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-full bg-cell-future text-ink"
          >
            <Icon name="x" size={16} />
          </button>
        </div>
        <CertificationPhoto
          src={certificationPhotoUrl(target.certificationId)}
          alt={`${target.displayName}님의 ${date} ${statusLabel} 사진${time ? `, ${time}에 올림` : ''}`}
          fit="contain"
          className="aspect-[424/300] rounded-2xl"
          placeholderClassName="bg-cell-future"
          iconSize={24}
        />
        {canReject && (
          <Button
            variant="outline"
            size="medium"
            className="w-full"
            aria-label={`${target.displayName}님의 ${date} 인증 반려`}
            aria-haspopup="dialog"
            onClick={() => setConfirming(true)}
          >
            반려
          </Button>
        )}
      </div>
      {confirming && (
        <RejectDialog
          groupId={groupId}
          target={target}
          today={today}
          onCancel={() => setConfirming(false)}
          onRejected={onRejected}
        />
      )}
    </div>,
    document.body,
  )
}
