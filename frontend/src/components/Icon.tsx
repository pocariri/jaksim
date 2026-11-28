// Figma 아이콘(프레임 5:2). Figma에서 내려받은 그림 파일을 마스크로 써서 색은 글자 색(currentColor)을 따른다.
// 선 굵기가 크기마다 달라서(12·16px은 1.5px, 20·24px은 2px) 크기별 파일을 따로 둔다.
import alert16 from '../assets/icons/alert-16.svg'
import alert20 from '../assets/icons/alert-20.svg'
import calendar16 from '../assets/icons/calendar-16.svg'
import calendar20 from '../assets/icons/calendar-20.svg'
import check16 from '../assets/icons/check-16.svg'
import chevronRight20 from '../assets/icons/chevron-right-20.svg'
import copy16 from '../assets/icons/copy-16.svg'
import crown12 from '../assets/icons/crown-12.svg'
import info20 from '../assets/icons/info-20.svg'
import plus16 from '../assets/icons/plus-16.svg'
import users16 from '../assets/icons/users-16.svg'
import users24 from '../assets/icons/users-24.svg'

const SOURCES = {
  alert: { 16: alert16, 20: alert20 },
  calendar: { 16: calendar16, 20: calendar20 },
  check: { 16: check16 },
  chevronRight: { 20: chevronRight20 },
  copy: { 16: copy16 },
  crown: { 12: crown12 },
  info: { 20: info20 },
  plus: { 16: plus16 },
  users: { 16: users16, 24: users24 },
} as const

export type IconName = keyof typeof SOURCES
type IconSize<N extends IconName> = keyof (typeof SOURCES)[N]

interface IconProps<N extends IconName> {
  name: N
  size: IconSize<N>
  className?: string
}

/** 꾸밈용이라 화면 낭독기에는 숨긴다. 뜻은 옆 글자로 전한다. */
export function Icon<N extends IconName>({ name, size, className = '' }: IconProps<N>) {
  const source = (SOURCES[name] as Record<number, string>)[size as number]
  const url = `url("${source}")`
  return (
    <span
      aria-hidden="true"
      className={`inline-block shrink-0 bg-current ${className}`}
      style={{
        width: size as number,
        height: size as number,
        maskImage: url,
        WebkitMaskImage: url,
        maskSize: '100% 100%',
        WebkitMaskSize: '100% 100%',
        maskRepeat: 'no-repeat',
        WebkitMaskRepeat: 'no-repeat',
      }}
    />
  )
}
