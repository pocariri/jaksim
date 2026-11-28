// Figma 아이콘 Spinner(프레임 5:2). 그림 파일을 마스크로 써서 색은 글자 색(currentColor)을 따른다.
import spinner16 from '../assets/icons/spinner-16.svg'
import spinner20 from '../assets/icons/spinner-20.svg'
import spinner32 from '../assets/icons/spinner-32.svg'

const SOURCES = { 16: spinner16, 20: spinner20, 32: spinner32 } as const

interface SpinnerProps {
  /** 16(작은 버튼), 20(큰 버튼), 32(사진 자리의 올리는 중) */
  size?: keyof typeof SOURCES
  className?: string
}

/** 꾸밈용이라 화면 낭독기에는 숨긴다. 상태 알림은 쓰는 쪽에서 글자로 한다. */
export function Spinner({ size = 20, className = '' }: SpinnerProps) {
  const url = `url("${SOURCES[size]}")`
  return (
    <span
      aria-hidden="true"
      className={`inline-block shrink-0 bg-current motion-safe:animate-spin ${className}`}
      style={{
        width: size,
        height: size,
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
