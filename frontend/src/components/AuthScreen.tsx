// 로그인·가입 화면 틀(Figma V12: PC 76:7873, 76:7902 / 폰 76:8476, 76:8505, 76:8539, 76:8576). 앱 틀(레일·탭 줄) 없이
// 가로형 로고 + 한 줄 소개, 카드, 다른 화면으로 가는 링크를 세로로 놓는다.
// 폰: bg/page 바탕, 좌우 16px, 위아래 48px, 요소 간격 24px, 로고 0.9배(심볼 36px).
// PC(md 이상): bg/window-outer 바탕, 화면 가운데에 폭 400px 카드, 위아래 64px, 로고 1배(심볼 40px).
// 카드: 카드 공통(CARD) — 흰 표면, 테두리·그림자 없음, 둥글기 28px, 안쪽 폰 20px · PC 28px, 항목 간격 16px.
// 다른 화면으로 가는 링크는 글자 버튼(짙은 Bold).
import type { FormEventHandler, ReactNode } from 'react'
import { Link } from 'react-router'
import { CARD } from './cardStyle'
import { LogoHorizontal } from './Logo'
import { Spinner } from './Spinner'

interface AuthScreenProps {
  /** 카드 제목(화면의 h1) */
  title: string
  onSubmit: FormEventHandler<HTMLFormElement>
  children: ReactNode
  /** 아래 안내 문장, 예: '아직 계정이 없나요?' */
  switchText: string
  switchLabel: string
  switchTo: string
  /** 로그인·가입 화면을 오가도 원래 가려던 주소(state.from)를 잃지 않게 넘긴다. */
  switchState?: unknown
}

export function AuthScreen({
  title,
  onSubmit,
  children,
  switchText,
  switchLabel,
  switchTo,
  switchState,
}: AuthScreenProps) {
  return (
    <div className="flex min-h-screen flex-col items-center gap-6 px-4 py-12 md:justify-center md:bg-outer md:py-16">
      <div className="flex flex-col items-center gap-1 text-center">
        <p className="md:hidden">
          <LogoHorizontal size="medium" />
        </p>
        <p className="hidden md:block">
          <LogoHorizontal size="large" />
        </p>
        <p className="text-base text-ink-sub">친구끼리 하는 습관 내기</p>
      </div>
      <form
        noValidate
        onSubmit={onSubmit}
        aria-labelledby="auth-title"
        className={`${CARD} md:w-100`}
      >
        <h1 id="auth-title" className="text-card-title font-medium text-ink">
          {title}
        </h1>
        {children}
      </form>
      <p className="flex items-center text-sm text-ink-sub">
        {switchText}
        <Link
          to={switchTo}
          state={switchState}
          className="inline-flex h-9 items-center rounded-full px-3 font-bold text-ink"
        >
          {switchLabel}
        </Link>
      </p>
    </div>
  )
}

/** 로그인 여부를 확인하는 동안 보이는 화면 */
export function AuthChecking() {
  return (
    <div className="flex min-h-screen items-center justify-center">
      <p role="status" className="flex items-center gap-2 text-sm text-ink-sub">
        <Spinner size={20} className="text-ink" />
        불러오는 중
      </p>
    </div>
  )
}
