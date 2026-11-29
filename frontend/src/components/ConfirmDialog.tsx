// Figma v3/Dialog(30:519), 화면 34:5117(반려 확인 창), 34:5784(면제 승인), 34:6077(면제 거절).
// V12(75:7772 반려 확인 창, 76:9962 면제 승인, 76:10150 면제 거절): 제목(18 Medium) + 설명(16 Regular 보조 글자) + (오류 Alert)
// + 버튼 둘(취소 보조 / 확인, 반반). 폭 320px, 안쪽 24px, 둥글기 16px, 흰 바탕, 그림자 없음, 뒤에 neutral/dark 50% 막.
// 막은 화면 전체(z-50)를 덮으므로 폰의 아래 탭 줄(z-40)이 창의 버튼을 가리지 않는다.
// Tone: Default(짙은 주 버튼 확인) / Danger(cell/missed-icon 위험 버튼: 인증 반려). 위험 버튼은 이 창에서만 쓴다.
//
// 접근성
// - role="alertdialog", aria-modal, 제목(aria-labelledby)과 설명(aria-describedby)을 잇는다.
// - 열리면 "취소"에 포커스를 둔다(실수로 확인하지 않게). Tab·Shift+Tab은 창 안에서만 돈다(창 뒤는 inert).
// - Esc와 취소로 닫힌다. 막을 눌러서는 닫지 않는다. 처리 중에는 닫지 않는다(두 번 보내거나 결과를 놓치지 않게).
// - 닫히면 열기 전에 포커스가 있던 요소(누른 버튼)로 돌려준다. 그 요소가 화면에서 사라졌으면 쓰는 쪽이 정한다.
// - 다른 창(사진 크게 보기) 위에 떠도 키 입력이 아래 창으로 전해지지 않게 막는다(포털도 React 트리로는 이벤트가 올라간다).
import { useEffect, useId, useRef, type KeyboardEvent, type ReactNode } from 'react'
import { createPortal } from 'react-dom'
import { trapTab, useModalLayer } from '../lib/modalLayer'
import { Alert } from './Alert'
import { Button } from './Button'

interface ConfirmDialogProps {
  title: string
  description: ReactNode
  confirmLabel: string
  /** 처리 중일 때 확인 버튼의 글자 */
  confirmLoadingLabel?: string
  tone?: 'default' | 'danger'
  /** 확인 요청을 보내는 중 */
  pending?: boolean
  /** 서버 오류 문장. 있으면 버튼 위에 Alert(Error, role="alert")로 보여 준다. */
  error?: string | null
  /** 같은 문장의 오류가 다시 나도 새로 읽히게 바꾸는 값(예: 요청 시각) */
  errorKey?: number | string
  onConfirm: () => void
  onCancel: () => void
}

export function ConfirmDialog({
  title,
  description,
  confirmLabel,
  confirmLoadingLabel = '처리 중',
  tone = 'default',
  pending = false,
  error = null,
  errorKey,
  onConfirm,
  onCancel,
}: ConfirmDialogProps) {
  const id = useId()
  const layerRef = useRef<HTMLDivElement>(null)
  const dialogRef = useRef<HTMLDivElement>(null)
  const cancelRef = useRef<HTMLButtonElement>(null)
  const openerRef = useRef<Element | null>(null)

  useModalLayer(layerRef)

  // 열 때 포커스가 있던 요소를 기억해 두고 "취소"로 옮긴다. 닫힐 때(inert가 풀린 뒤) 그 요소로 돌려준다.
  // StrictMode의 두 번째 실행에서는 이미 "취소"에 포커스가 있으므로 처음 기억한 요소를 그대로 둔다.
  useEffect(() => {
    openerRef.current ??= document.activeElement
    cancelRef.current?.focus()
    return () => {
      const opener = openerRef.current
      if (opener instanceof HTMLElement && opener.isConnected) opener.focus()
    }
  }, [])

  function handleKeyDown(event: KeyboardEvent<HTMLDivElement>) {
    // 아래에 깔린 창(사진 크게 보기)의 Esc·Tab 처리가 함께 돌지 않게 한다.
    event.stopPropagation()
    if (event.key === 'Escape') {
      event.preventDefault()
      if (!pending) onCancel()
      return
    }
    trapTab(event, dialogRef.current)
  }

  return createPortal(
    <div ref={layerRef} className="fixed inset-0 z-50 flex items-center justify-center bg-scrim p-4">
      <div
        ref={dialogRef}
        role="alertdialog"
        aria-modal="true"
        aria-labelledby={`${id}-title`}
        aria-describedby={`${id}-description`}
        onKeyDown={handleKeyDown}
        className="flex max-h-full w-full max-w-80 flex-col gap-5 overflow-y-auto rounded-2xl bg-surface p-6"
      >
        <div className="flex flex-col gap-2">
          <h2 id={`${id}-title`} className="text-card-title font-medium break-words text-ink">
            {title}
          </h2>
          <div id={`${id}-description`} className="text-base break-words text-ink-sub">
            {description}
          </div>
        </div>
        {error && <Alert key={errorKey}>{error}</Alert>}
        <div className="flex gap-2">
          <Button ref={cancelRef} variant="secondary" className="min-w-0 flex-1" disabled={pending} onClick={onCancel}>
            취소
          </Button>
          <Button
            variant={tone === 'danger' ? 'danger' : 'primary'}
            className="min-w-0 flex-1"
            loading={pending}
            loadingLabel={confirmLoadingLabel}
            onClick={onConfirm}
          >
            {confirmLabel}
          </Button>
        </div>
      </div>
    </div>,
    document.body,
  )
}
