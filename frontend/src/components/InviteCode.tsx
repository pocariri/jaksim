// 초대 코드 + 복사. State: Default / Copied(복사 직후 잠깐 "복사했어요"). 코드는 방장과 구성원 모두에게 보인다.
// variant
// - panel(기본, Figma V12 76:8063 "만든 직후"): 세이지(accent/subtle) 상자, 가운데 정렬. "초대 코드"(14, #545454),
//   8자리 코드(28 Bold, 자간 4px), 보조 버튼 "복사".
// - popover(현황판 "초대하기"를 누르면 열리는 카드, 이전 시안 55:4103의 배치를 V12 색으로): 왼쪽 정렬.
//   "초대 코드"(14, 보조 글자), 코드(28 Bold) 오른쪽에 36px 짙은 원형 복사 버튼, 아래 안내 문장(12, 보조 글자).
import { useEffect, useRef, useState } from 'react'
import { Button } from './Button'
import { Icon } from './Icon'

const COPIED_MS = 2000

/**
 * 클립보드에 글자를 넣는다. navigator.clipboard는 HTTPS(또는 localhost)에서만 있으므로,
 * HTTP로 서비스할 때를 위해 옛 방식(execCommand)으로 한 번 더 시도한다.
 */
async function copyText(text: string): Promise<boolean> {
  try {
    if (navigator.clipboard && window.isSecureContext) {
      await navigator.clipboard.writeText(text)
      return true
    }
  } catch {
    // 아래 옛 방식으로 넘어간다
  }
  const active = document.activeElement as HTMLElement | null
  const textarea = document.createElement('textarea')
  textarea.value = text
  textarea.setAttribute('readonly', '')
  textarea.style.position = 'fixed'
  textarea.style.opacity = '0'
  document.body.appendChild(textarea)
  textarea.select()
  let copied = false
  try {
    copied = document.execCommand('copy')
  } catch {
    copied = false
  }
  textarea.remove()
  active?.focus() // 복사 버튼에서 포커스가 사라지지 않게 되돌린다
  return copied
}

type CopyState = 'idle' | 'copied' | 'failed'

export function InviteCode({ code, variant = 'panel' }: { code: string; variant?: 'panel' | 'popover' }) {
  const [state, setState] = useState<CopyState>('idle')
  const timer = useRef<number | undefined>(undefined)

  useEffect(() => () => window.clearTimeout(timer.current), [])

  async function handleCopy() {
    const copied = await copyText(code)
    window.clearTimeout(timer.current)
    setState(copied ? 'copied' : 'failed')
    if (copied) timer.current = window.setTimeout(() => setState('idle'), COPIED_MS)
  }

  const status = (
    // 복사 결과를 화면 낭독기에도 알린다
    <p role="status" className={state === 'failed' ? 'text-xs text-ink-sub' : 'sr-only'}>
      {state === 'copied' && '초대 코드를 복사했어요.'}
      {state === 'failed' && '복사하지 못했어요. 코드를 눌러 선택한 뒤 직접 복사해 주세요.'}
    </p>
  )

  if (variant === 'popover') {
    return (
      <div className="flex w-full flex-col gap-2">
        <p className="text-sm text-ink-sub">초대 코드</p>
        <div className="flex items-center gap-3">
          <p className="min-w-0 flex-1 text-number font-bold break-all text-ink select-all">{code}</p>
          <button
            type="button"
            onClick={() => void handleCopy()}
            aria-label={state === 'copied' ? '초대 코드 복사했어요' : '초대 코드 복사'}
            title={state === 'copied' ? '복사했어요' : '복사'}
            className="flex size-9 shrink-0 cursor-pointer items-center justify-center rounded-full bg-ink text-ink-inverse"
          >
            <Icon name={state === 'copied' ? 'check' : 'copy'} size={16} />
          </button>
        </div>
        <p className="text-xs text-ink-sub">친구에게 초대 코드를 알려 주세요. 코드를 입력하면 바로 참여할 수 있어요.</p>
        {status}
      </div>
    )
  }

  return (
    <div className="flex w-full flex-col items-center gap-2 rounded-2xl bg-sage p-5">
      <p className="text-sm font-medium text-ink-on-subtle">초대 코드</p>
      <p className="text-code font-bold break-all text-ink select-all">{code}</p>
      <Button
        variant="secondary"
        size="small"
        icon={<Icon name={state === 'copied' ? 'check' : 'copy'} size={16} />}
        onClick={() => void handleCopy()}
        aria-label={state === 'copied' ? '초대 코드 복사했어요' : '초대 코드 복사'}
      >
        {state === 'copied' ? '복사했어요' : '복사'}
      </Button>
      {status}
    </div>
  )
}
