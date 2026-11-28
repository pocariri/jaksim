// Figma v3/Alert(30:493). 연한 배경 + 기호 + 짙은 글자. 둥글기 16px, 안쪽 16px/12px.
// Error: 서버 message를 그대로 보여 준다. role="alert"로 화면 낭독기에 바로 알린다.
// Info: 안내(기간 아님 등). Warning: 반려 안내.
// 기호는 글자가 아니므로 Figma의 기호 색(status/*-icon, brand/primary)을 쓴다. 글자는 늘 짙은 글자(ink)다.
import type { ReactNode } from 'react'
import { Icon } from './Icon'

export type AlertTone = 'error' | 'info' | 'warning'

const TONE: Record<AlertTone, { box: string; icon: string }> = {
  error: { box: 'bg-danger-soft', icon: 'text-danger-icon' },
  info: { box: 'bg-accent-soft', icon: 'text-accent' },
  warning: { box: 'bg-warning-soft', icon: 'text-warning-icon' },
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
