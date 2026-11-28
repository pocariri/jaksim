// Figma v3/InviteCode(30:503). 연파랑 바탕, 둥글기 16px, 안쪽 20px. 8자리 초대 코드 큰 글자 + 복사 버튼.
// State: Default / Copied(복사 직후 잠깐 "복사했어요"). 코드는 방장과 구성원 모두에게 보인다.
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

export function InviteCode({ code }: { code: string }) {
  const [state, setState] = useState<CopyState>('idle')
  const timer = useRef<number | undefined>(undefined)

  useEffect(() => () => window.clearTimeout(timer.current), [])

  async function handleCopy() {
    const copied = await copyText(code)
    window.clearTimeout(timer.current)
    setState(copied ? 'copied' : 'failed')
    if (copied) timer.current = window.setTimeout(() => setState('idle'), COPIED_MS)
  }

  return (
    <div className="flex w-full flex-col items-center gap-2 rounded-2xl bg-accent-soft p-5">
      <p className="text-sm font-medium text-ink-sub">초대 코드</p>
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
      {/* 복사 결과를 화면 낭독기에도 알린다 */}
      <p role="status" className={state === 'failed' ? 'text-xs text-ink-sub' : 'sr-only'}>
        {state === 'copied' && '초대 코드를 복사했어요.'}
        {state === 'failed' && '복사하지 못했어요. 코드를 눌러 선택한 뒤 직접 복사해 주세요.'}
      </p>
    </div>
  )
}
