// 사진 크게 보기 창(Figma PhotoViewer 8:272 Viewer=Member, 화면 12:3606).
// 이름 + 상태 배지, 날짜, 사진(4:3 자리, 사진은 비율을 지킨다), 닫기. 뒤에는 bg/scrim 막을 깐다.
// 반려 버튼(Viewer=Owner)은 반려 기능(US6)에서 더한다.
//
// 접근성
// - role="dialog", aria-modal, 이름(제목)으로 창 이름을 단다.
// - 열리면 닫기 버튼으로 포커스를 옮긴다. Tab·Shift+Tab은 창 안에서만 돈다(창 뒤 화면은 inert).
// - Esc, 닫기 버튼, 창 바깥(막) 누르기로 닫는다. 닫으면 연 칸으로 포커스를 돌려준다(돌려주는 일은 쓰는 쪽이 한다).
// - 열려 있는 동안 창 뒤 화면은 스크롤되지 않는다.
import { useEffect, useRef, type KeyboardEvent } from 'react'
import { createPortal } from 'react-dom'
import { certificationPhotoUrl } from '../api/board'
import { formatKoreanDate } from '../lib/format'
import { DayStatusBadge } from './Badge'
import { Button } from './Button'
import type { PhotoTarget } from './CalendarTable'
import { CertificationPhoto } from './CertificationPhoto'

interface PhotoModalProps {
  target: PhotoTarget
  onClose: () => void
}

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), [tabindex]:not([tabindex="-1"])'

export function PhotoModal({ target, onClose }: PhotoModalProps) {
  const dialogRef = useRef<HTMLDivElement>(null)
  const closeRef = useRef<HTMLButtonElement>(null)

  // 창 뒤 화면: 스크롤을 막고, 키보드·화면 낭독기가 닿지 않게 inert로 둔다.
  useEffect(() => {
    const root = document.getElementById('root')
    const { overflow } = document.body.style
    document.body.style.overflow = 'hidden'
    root?.setAttribute('inert', '')
    closeRef.current?.focus()
    return () => {
      document.body.style.overflow = overflow
      root?.removeAttribute('inert')
    }
  }, [])

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    if (event.key === 'Escape') {
      event.stopPropagation()
      onClose()
      return
    }
    if (event.key !== 'Tab' || !dialogRef.current) return
    const focusable = Array.from(dialogRef.current.querySelectorAll<HTMLElement>(FOCUSABLE))
    if (focusable.length === 0) return
    const first = focusable[0]
    const last = focusable[focusable.length - 1]
    const active = document.activeElement
    if (event.shiftKey && (active === first || !dialogRef.current.contains(active))) {
      event.preventDefault()
      last.focus()
    } else if (!event.shiftKey && (active === last || !dialogRef.current.contains(active))) {
      event.preventDefault()
      first.focus()
    }
  }

  const date = formatKoreanDate(target.date)
  const statusLabel = target.status === 'CERTIFIED' ? '인증' : '반려된'

  return createPortal(
    <div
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
        className="flex max-h-full w-full max-w-120 flex-col gap-4 overflow-y-auto rounded-3xl bg-surface p-6 shadow-dialog"
      >
        <div className="flex items-center gap-2">
          <div className="flex min-w-0 flex-1 flex-col">
            <div className="flex min-w-0 items-center gap-2">
              <h2 id="photo-modal-title" className="truncate text-lg font-bold text-ink">
                {target.displayName}
              </h2>
              <DayStatusBadge status={target.status} />
            </div>
            <p id="photo-modal-date" className="text-sm text-ink-sub">
              {date}
            </p>
          </div>
          <Button ref={closeRef} variant="text" size="small" onClick={onClose} aria-label="사진 창 닫기">
            닫기
          </Button>
        </div>
        <CertificationPhoto
          src={certificationPhotoUrl(target.certificationId)}
          alt={`${target.displayName}님의 ${date} ${statusLabel} 사진`}
          fit="contain"
          className="aspect-4/3 rounded-xl"
        />
      </div>
    </div>,
    document.body,
  )
}
