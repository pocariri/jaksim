// Figma v3/Alert(30:493)를 V12 색으로. 연한 배경 + 기호 + 짙은 글자. 둥글기 16px, 안쪽 16px/12px.
// Error: cell/missed 바탕·기호. 서버 message를 그대로 보여 준다. role="alert"로 화면 낭독기에 바로 알린다.
// Info: 세이지(accent/subtle) 바탕 + 짙은 기호(안내, 기간 아님 등). Warning: cell/rejected 바탕·기호(반려 안내).
// 글자는 늘 짙은 글자(ink)다.
import type { ReactNode } from 'react'
import { Icon } from './Icon'

export type AlertTone = 'error' | 'info' | 'warning'

const TONE: Record<AlertTone, { box: string; icon: string }> = {
  error: { box: 'bg-danger-soft', icon: 'text-danger' },
  info: { box: 'bg-sage', icon: 'text-ink' },
  warning: { box: 'bg-warning-soft', icon: 'text-warning' },
}

interface AlertProps {
  tone?: AlertTone
  children: ReactNode
  className?: string
}

export function Alert({ tone = 'error', children, className = '' }: AlertProps) {
  return (
    <div
      role={tone === 'error' ? 'alert' : undefined}
      className={`flex w-full items-start gap-2 rounded-2xl px-4 py-3 ${TONE[tone].box} ${className}`}
    >
      <Icon name={tone === 'info' ? 'info' : 'alert'} size={20} className={TONE[tone].icon} />
      <p className="min-w-0 flex-1 text-sm font-medium break-words text-ink">{children}</p>
    </div>
  )
}
