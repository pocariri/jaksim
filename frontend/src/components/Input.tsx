// Figma v3/Input(30:389). 이름표 + 입력 칸 + 도움말/오류 문장.
// Type: Text(글자·비밀번호·초대 코드), Date(input type=date), Won(숫자, 오른쪽 정렬 + "원").
// State: Default(자리 표시 글자) / Filled / Focus(파랑 2px 테두리) / Error(빨강 2px 테두리 + 기호 + 오류 문장) / Disabled.
// 2px 테두리는 1px 테두리 + 안쪽 1px 링으로 그려 포커스·오류 때 내용이 밀리지 않게 한다.
// 오류가 있으면 도움말 자리에 오류 문장을 보여 주고 aria-invalid, aria-describedby로 입력 칸과 잇는다.
import { useId, type InputHTMLAttributes, type Ref } from 'react'
import { formatWon } from '../lib/format'
import { Icon } from './Icon'

export type InputType = 'text' | 'password' | 'date' | 'won'

export interface InputProps
  extends Omit<InputHTMLAttributes<HTMLInputElement>, 'type' | 'value' | 'onChange' | 'children'> {
  label: string
  type?: InputType
  /** Won은 숫자만 담은 문자열(예: '1000'). 화면에는 1,000으로 보인다. */
  value: string
  /** Won은 숫자만 남겨서 넘긴다. */
  onValueChange: (value: string) => void
  helper?: string
  /** 있으면 Error 상태가 되고 도움말 대신 이 문장을 보여 준다. */
  error?: string
  /** Won에서 받을 숫자 자릿수 */
  maxDigits?: number
  ref?: Ref<HTMLInputElement>
  className?: string
}

export function Input({
  label,
  type = 'text',
  value,
  onValueChange,
  helper,
  error,
  maxDigits = 9,
  disabled = false,
  id,
  ref,
  className = '',
  ...rest
}: InputProps) {
  const autoId = useId()
  const inputId = id ?? `${autoId}-input`
  const messageId = `${autoId}-message`
  const hasError = Boolean(error) && !disabled
  const message = hasError ? error : helper

  // Figma v3/Input: 비활성은 bg/page + border/card, 오류 테두리는 status/missed-icon(테두리라 기호 색). 오류 문장은 짙은 danger.
  const field = disabled
    ? 'border-line bg-page text-ink-disabled'
    : hasError
      ? 'border-danger-icon bg-surface text-ink ring-1 ring-inset ring-danger-icon focus-within:border-accent focus-within:ring-accent'
      : 'border-line-strong bg-surface text-ink focus-within:border-accent focus-within:ring-1 focus-within:ring-inset focus-within:ring-accent'

  // 칸 테두리가 포커스를 보여 주므로 입력 요소 자체의 윤곽선은 끈다.
  const inputBase =
    'h-full min-w-0 flex-1 bg-transparent text-base outline-none placeholder:text-ink-mute focus-visible:outline-none disabled:cursor-not-allowed disabled:placeholder:text-ink-disabled'

  let control
  if (type === 'won') {
    control = (
      <>
        <input
          ref={ref}
          id={inputId}
          type="text"
          inputMode="numeric"
          autoComplete="off"
          value={formatWon(value)}
          onChange={(event) => onValueChange(event.target.value.replace(/\D/g, '').slice(0, maxDigits))}
          disabled={disabled}
          aria-invalid={hasError || undefined}
          aria-describedby={message ? messageId : undefined}
          className={`${inputBase} text-right`}
          {...rest}
        />
        <span aria-hidden="true" className={`shrink-0 text-base font-medium ${disabled ? 'text-ink-disabled' : 'text-ink-sub'}`}>
          원
        </span>
      </>
    )
  } else if (type === 'date') {
    // 브라우저의 달력 단추는 투명하게 두고 Figma의 달력 기호를 그 자리에 겹친다(누르면 달력이 열린다).
    control = (
      <>
        <input
          ref={ref}
          id={inputId}
          type="date"
          value={value}
          onChange={(event) => onValueChange(event.target.value)}
          disabled={disabled}
          aria-invalid={hasError || undefined}
          aria-describedby={message ? messageId : undefined}
          className={`${inputBase} pr-7 ${value === '' && !disabled ? 'text-ink-mute' : ''} [&::-webkit-calendar-picker-indicator]:absolute [&::-webkit-calendar-picker-indicator]:right-4 [&::-webkit-calendar-picker-indicator]:m-0 [&::-webkit-calendar-picker-indicator]:size-5 [&::-webkit-calendar-picker-indicator]:cursor-pointer [&::-webkit-calendar-picker-indicator]:p-0 [&::-webkit-calendar-picker-indicator]:opacity-0`}
          {...rest}
        />
        {/* Firefox는 달력 단추를 숨길 수 없어 자기 단추를 그대로 보여 주므로, 기호가 둘이 되지 않게 이 기호를 뺀다. */}
        <Icon
          name="calendar"
          size={20}
          className={`pointer-events-none absolute right-4 [@supports(-moz-appearance:none)]:hidden ${disabled ? 'text-ink-disabled' : 'text-ink-sub'}`}
        />
      </>
    )
  } else {
    control = (
      <input
        ref={ref}
        id={inputId}
        type={type}
        value={value}
        onChange={(event) => onValueChange(event.target.value)}
        disabled={disabled}
        aria-invalid={hasError || undefined}
        aria-describedby={message ? messageId : undefined}
        className={inputBase}
        {...rest}
      />
    )
  }

  return (
    <div className={`flex w-full flex-col gap-2 ${className}`}>
      <label
        htmlFor={inputId}
        className={`text-sm font-medium ${disabled ? 'text-ink-disabled' : 'text-ink-sub'}`}
      >
        {label}
      </label>
      <div
        className={`relative flex h-13 w-full items-center gap-2 overflow-hidden rounded-xl border px-4 ${field}`}
      >
        {control}
      </div>
      {message && (
        <p id={messageId} className="flex items-start gap-1 text-xs">
          {hasError ? (
            <>
              <Icon name="alert" size={16} className="text-danger-icon" />
              <span className="min-w-0 flex-1 text-danger">
                <span className="sr-only">오류: </span>
                {error}
              </span>
            </>
          ) : (
            <span className={`min-w-0 flex-1 ${disabled ? 'text-ink-disabled' : 'text-ink-mute'}`}>
              {helper}
            </span>
          )}
        </p>
      )}
    </div>
  )
}
