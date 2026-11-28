// Figma v3/EmptyState(30:512). 기호 + 제목 + 설명 + (선택) 버튼.
// 그룹 없음, 오늘 올린 사진 없음, 정산 내역 없음, 면제 신청 없음에 쓴다.
import type { ReactNode } from 'react'
import { Icon } from './Icon'

interface EmptyStateProps {
  title: string
  description?: string
  /** 보통 Button(primary, small) 하나 */
  action?: ReactNode
  /** 제목 요소. 화면의 제목 단계에 맞춰 고른다. */
  titleAs?: 'h1' | 'h2' | 'h3' | 'p'
}

export function EmptyState({ title, description, action, titleAs: Title = 'h2' }: EmptyStateProps) {
  return (
    <div className="flex w-full flex-col items-center gap-3 px-6 py-8 text-center">
      <div className="flex size-14 items-center justify-center rounded-full bg-neutral text-ink-sub">
        <Icon name="users" size={24} />
      </div>
      <div className="flex w-full flex-col gap-1">
        <Title className="text-base font-bold text-ink">{title}</Title>
        {description && <p className="text-sm text-ink-sub">{description}</p>}
      </div>
      {action}
    </div>
  )
}
