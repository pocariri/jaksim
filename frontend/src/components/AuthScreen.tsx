// 로그인·가입 화면 틀(Figma 34:2534, 34:2574, 34:2619 / 34:2655, 34:2706, 34:2763). 앱 틀(사이드바·탭 줄) 없이
// 서비스 이름, 카드, 다른 화면으로 가는 링크를 세로로 놓는다.
// 폰: 좌우 16px, 위아래 48px, 요소 간격 24px, 서비스 이름 28px(Number/28).
// PC(md 이상): 바탕 위 화면 가운데에 폭 400px 카드, 위아래 64px, 서비스 이름 40px(Display/40).
// 카드: 카드 공통(CARD) — 흰 표면 + 1px 테두리, 그림자 없음, 둥글기 16px, 안쪽 20px, 항목 간격 16px.
import type { FormEventHandler, ReactNode } from 'react'
import { Link } from 'react-router'
import { CARD } from './cardStyle'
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
    <div className="flex min-h-screen flex-col items-center gap-6 px-4 py-12 md:justify-center md:py-16">
      <div className="flex flex-col items-center gap-1 text-center">
        <p className="text-number font-bold text-accent md:text-display">작심내기</p>
        <p className="text-base text-ink-sub">친구끼리 하는 습관 내기</p>
      </div>
      <form
        noValidate
        onSubmit={onSubmit}
        aria-labelledby="auth-title"
        className={`${CARD} md:w-100`}
      >
        <h1 id="auth-title" className="text-lg font-bold text-ink">
          {title}
        </h1>
        {children}
      </form>
      <p className="flex items-center text-sm text-ink-sub">
        {switchText}
        <Link
          to={switchTo}
          state={switchState}
          className="inline-flex h-9 items-center rounded-full px-3 font-bold text-accent active:bg-accent-soft"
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
        <Spinner size={20} className="text-accent" />
        불러오는 중
      </p>
    </div>
  )
}
