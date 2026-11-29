// Figma v12/Logo/B/Symbol(68:675, 검정 동전 + 라임 체크)과 v12/Logo/B/Horizontal(68:698, 심볼 + "작심내기").
// 심볼 그림은 Figma에서 내려받은 SVG(assets/logo-symbol.svg)를 그대로 쓴다. 파비콘(public/favicon.svg)도 같은 그림이다.
// 가로형 크기(Figma 인스턴스 배율):
// - large(1배): 심볼 40px, 간격 10px, 글자 24 Bold(자간 -0.48px). PC 로그인·가입.
// - medium(0.9배): 심볼 36px, 간격 9px, 글자 21.6px. 폰 로그인·가입.
// - small(0.8배, 간격은 Figma대로 8px): 심볼 32px, 글자 19.2px. 폰 위쪽 줄.
import logoSymbol from '../assets/logo-symbol.svg'

/** 심볼만. 꾸밈이라 화면 낭독기에는 숨긴다(쓰는 쪽이 링크·제목에 이름을 단다). */
export function LogoSymbol({ size = 40, className = '' }: { size?: 32 | 36 | 40; className?: string }) {
  return <img src={logoSymbol} alt="" aria-hidden="true" width={size} height={size} className={`shrink-0 ${className}`} />
}

const HORIZONTAL = {
  large: { symbol: 40, gap: 'gap-2.5', text: 'text-2xl tracking-[-0.48px]' },
  medium: { symbol: 36, gap: 'gap-[9px]', text: 'text-[21.6px] tracking-[-0.432px]' },
  small: { symbol: 32, gap: 'gap-2', text: 'text-[19.2px] tracking-[-0.384px]' },
} as const

/** 가로형: 심볼 + "작심내기". 글자가 보이므로 이름은 글자가 전한다. */
export function LogoHorizontal({ size = 'large' }: { size?: keyof typeof HORIZONTAL }) {
  const { symbol, gap, text } = HORIZONTAL[size]
  return (
    <span className={`flex items-center ${gap}`}>
      <LogoSymbol size={symbol} />
      <span className={`leading-normal font-bold whitespace-nowrap text-ink ${text}`}>작심내기</span>
    </span>
  )
}
