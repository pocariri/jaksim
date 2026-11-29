// PC 레일 메뉴 묶음의 시작 높이를 들고 있는 틀(lib/railNavTop.ts). 앱 틀(RequireAuth)이 감싼다.
import { useState, type ReactNode } from 'react'
import { DEFAULT_RAIL_NAV_TOP, RailNavTopContext } from '../lib/railNavTop'

export function RailNavTopProvider({ children }: { children: ReactNode }) {
  const [top, setTop] = useState<number | null>(null)
  return (
    <RailNavTopContext.Provider value={{ top: top ?? DEFAULT_RAIL_NAV_TOP, setTop }}>
      {children}
    </RailNavTopContext.Provider>
  )
}
