// PC 레일의 메뉴 묶음(현황판·오늘 인증·내 그룹)이 시작하는 높이(창 윗변에서 px).
// Figma v12/Rail: 위 여백 20 + 로고 40 + 간격 208 = 268px. 현황판(69:7305)에서는 이 값이 첫 카드 윗변과 같다.
// 현황판의 제목 줄은 목표 길이에 따라 높이가 바뀌므로, 현황판이 첫 카드의 실제 위치를 재서 알려 준다(useRailNavAnchor).
// 다른 화면은 기본값 268px을 쓴다(Figma 내 그룹·오늘 인증 PC도 268px). 값은 RailNavTopProvider(앱 틀)가 들고 있다.
import { createContext, useContext, useLayoutEffect, type RefObject } from 'react'

export const DEFAULT_RAIL_NAV_TOP = 268

export interface RailNavTop {
  top: number
  setTop: (top: number | null) => void
}

export const RailNavTopContext = createContext<RailNavTop>({ top: DEFAULT_RAIL_NAV_TOP, setTop: () => {} })

export function useRailNavTop(): number {
  return useContext(RailNavTopContext).top
}

/**
 * anchor 요소의 윗변이 스크롤 영역(#main) 안에서 어디에 있는지 재서 레일 메뉴의 시작 높이로 쓴다.
 * #main은 창 윗변에서 시작하므로 스크롤 영역 안의 위치가 곧 창 윗변에서의 높이다.
 * 창 크기·내용이 바뀌면 다시 재고, 화면을 떠나면 기본값으로 돌린다.
 */
export function useRailNavAnchor(anchor: RefObject<HTMLElement | null>) {
  const { setTop } = useContext(RailNavTopContext)
  useLayoutEffect(() => {
    const element = anchor.current
    const main = document.getElementById('main')
    if (!element || !main) return
    const measure = () => {
      const top = element.getBoundingClientRect().top - main.getBoundingClientRect().top + main.scrollTop
      setTop(Math.round(top))
    }
    measure()
    const observer = new ResizeObserver(measure)
    observer.observe(main)
    // 제목 줄 등 앞쪽 내용의 높이가 바뀌어도 다시 잰다.
    if (element.parentElement) observer.observe(element.parentElement)
    return () => {
      observer.disconnect()
      setTop(null)
    }
  }, [anchor, setTop])
}
