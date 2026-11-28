// Figma v3/Button(30:292). Type 4가지 × Size 2가지, 비활성, 처리 중.
// 위험(Danger) 버튼은 v3/Dialog의 확인 버튼 색(button/danger, #d22030 = danger)을 쓴다.
// Pressed는 :active로 나타낸다. 알약 모양(rounded-full).
import type { ButtonHTMLAttributes, MouseEvent, ReactNode, Ref } from 'react'
import { Spinner } from './Spinner'

export type ButtonVariant = 'primary' | 'secondary' | 'danger' | 'text'
export type ButtonSize = 'large' | 'small'

export interface ButtonProps extends ButtonHTMLAttributes<HTMLButtonElement> {
  variant?: ButtonVariant
  size?: ButtonSize
  /** 처리 중: 누를 수 없고 aria-busy를 단다. 글자는 loadingLabel로 바뀐다. */
  loading?: boolean
  loadingLabel?: string
  /** 글자 앞 아이콘. 선 색은 currentColor로 둔다. 크기는 큰 버튼 20px, 작은 버튼 16px. */
  icon?: ReactNode
  /** 포커스를 되돌려 줄 때 쓴다(예: 폼을 닫은 뒤 여는 버튼으로). */
  ref?: Ref<HTMLButtonElement>
}

const SIZE: Record<ButtonSize, string> = {
  large: 'h-13 text-base font-bold',
  small: 'h-9 text-sm font-bold',
}

// 채움 버튼은 좌우 여백이 Large 24px, Small 16px. 글자 버튼은 Large 16px, Small 12px.
const PADDING: Record<ButtonVariant, Record<ButtonSize, string>> = {
  primary: { large: 'px-6', small: 'px-4' },
  secondary: { large: 'px-6', small: 'px-4' },
  danger: { large: 'px-6', small: 'px-4' },
  text: { large: 'px-4', small: 'px-3' },
}

// 누를 수 있을 때(기본, 눌림)와 처리 중의 색
const ENABLED: Record<ButtonVariant, string> = {
  primary: 'bg-accent text-ink-inverse',
  secondary: 'bg-neutral text-ink',
  danger: 'bg-danger text-ink-inverse',
  text: 'bg-transparent text-accent',
}

const PRESSED: Record<ButtonVariant, string> = {
  primary: 'active:bg-accent-pressed',
  secondary: 'active:bg-neutral-pressed',
  danger: 'active:bg-danger-pressed',
  text: 'active:bg-accent-soft',
}

const DISABLED: Record<ButtonVariant, string> = {
  primary: 'bg-neutral text-ink-disabled',
  secondary: 'bg-neutral text-ink-disabled',
  danger: 'bg-neutral text-ink-disabled',
  text: 'bg-transparent text-ink-disabled',
}

export function Button({
  variant = 'primary',
  size = 'large',
  loading = false,
  loadingLabel = '처리 중',
  icon,
  disabled = false,
  type = 'button',
  className = '',
  children,
  onClick,
  ...rest
}: ButtonProps) {
  const tone = disabled
    ? `${DISABLED[variant]} cursor-not-allowed`
    : loading
      ? `${ENABLED[variant]} cursor-progress`
      : `${ENABLED[variant]} ${PRESSED[variant]} cursor-pointer`
  const iconSize = size === 'large' ? 'size-5' : 'size-4'

  // 처리 중에는 disabled 대신 aria-disabled를 써서 포커스를 잃지 않게 한다.
  function handleClick(event: MouseEvent<HTMLButtonElement>) {
    if (loading) {
      event.preventDefault()
      return
    }
    onClick?.(event)
  }

  return (
    <button
      type={type}
      disabled={disabled}
      aria-disabled={loading || undefined}
      aria-busy={loading || undefined}
      onClick={handleClick}
      className={`inline-flex shrink-0 items-center justify-center gap-2 rounded-full whitespace-nowrap ${SIZE[size]} ${PADDING[variant][size]} ${tone} ${className}`}
      {...rest}
    >
      {loading ? (
        <>
          <Spinner size={size === 'large' ? 20 : 16} />
          {loadingLabel}
        </>
      ) : (
        <>
          {icon && (
            <span aria-hidden="true" className={`inline-flex shrink-0 items-center justify-center ${iconSize}`}>
              {icon}
            </span>
          )}
          {children}
        </>
      )}
    </button>
  )
}
