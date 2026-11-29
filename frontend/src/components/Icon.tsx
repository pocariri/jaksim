// Figma 아이콘(프레임 5:2). Figma에서 내려받은 그림 파일을 마스크로 써서 색은 글자 색(currentColor)을 따른다.
// 선 굵기가 크기마다 달라서(12·16px은 1.5px, 20·24·32px은 2px) 크기별 파일을 따로 둔다.
// cellCheck·cellX·cellClock은 현황판 칸의 기호(Figma v2/BoardCell의 Glyph, 16px에 선 2px)다.
// grid·users(20)·logout은 사이드바(v2/Sidebar), coin은 숫자 카드(v2/Icon/Coin)에서 내려받았다.
// grid·camera(24)는 폰 아래 탭 줄(v3/TabBar 30:1348)에서 내려받았다. users(24)는 같은 모양이 이미 있다.
// V12(Screens v4 시안)에서 더한 것: cellCheck·cellX·cellClock(14, v7/BoardCell의 Glyph), plus·camera(18, 현황판의
// "초대하기"·"오늘 인증하기"), calendarBold(16, 현황판 오늘 날짜 알약, 선 2px), x(16, 사진 창 닫기), image(24, 사진 창 자리).
// check·x(12)는 V12 배지의 선 굵기(2px)로 바꿨다.
import alert12 from '../assets/icons/alert-12.svg'
import alert16 from '../assets/icons/alert-16.svg'
import alert20 from '../assets/icons/alert-20.svg'
import calendar16 from '../assets/icons/calendar-16.svg'
import calendar20 from '../assets/icons/calendar-20.svg'
import calendarBold16 from '../assets/icons/calendar-bold-16.svg'
import camera18 from '../assets/icons/camera-18.svg'
import camera20 from '../assets/icons/camera-20.svg'
import camera24 from '../assets/icons/camera-24.svg'
import camera32 from '../assets/icons/camera-32.svg'
import cellCheck14 from '../assets/icons/cell-check-14.svg'
import cellClock14 from '../assets/icons/cell-clock-14.svg'
import cellX14 from '../assets/icons/cell-x-14.svg'
import check12 from '../assets/icons/check-12.svg'
import check16 from '../assets/icons/check-16.svg'
import chevronRight20 from '../assets/icons/chevron-right-20.svg'
import clock12 from '../assets/icons/clock-12.svg'
import coin20 from '../assets/icons/coin-20.svg'
import copy16 from '../assets/icons/copy-16.svg'
import crown12 from '../assets/icons/crown-12.svg'
import grid20 from '../assets/icons/grid-20.svg'
import grid24 from '../assets/icons/grid-24.svg'
import image24 from '../assets/icons/image-24.svg'
import image32 from '../assets/icons/image-32.svg'
import info20 from '../assets/icons/info-20.svg'
import logout20 from '../assets/icons/logout-20.svg'
import plus16 from '../assets/icons/plus-16.svg'
import plus18 from '../assets/icons/plus-18.svg'
import refresh20 from '../assets/icons/refresh-20.svg'
import users16 from '../assets/icons/users-16.svg'
import users20 from '../assets/icons/users-20.svg'
import users24 from '../assets/icons/users-24.svg'
import x12 from '../assets/icons/x-12.svg'
import x16 from '../assets/icons/x-16.svg'

const SOURCES = {
  alert: { 12: alert12, 16: alert16, 20: alert20 },
  calendar: { 16: calendar16, 20: calendar20 },
  calendarBold: { 16: calendarBold16 },
  camera: { 18: camera18, 20: camera20, 24: camera24, 32: camera32 },
  cellCheck: { 14: cellCheck14 },
  cellClock: { 14: cellClock14 },
  cellX: { 14: cellX14 },
  check: { 12: check12, 16: check16 },
  chevronRight: { 20: chevronRight20 },
  clock: { 12: clock12 },
  coin: { 20: coin20 },
  copy: { 16: copy16 },
  crown: { 12: crown12 },
  grid: { 20: grid20, 24: grid24 },
  image: { 24: image24, 32: image32 },
  info: { 20: info20 },
  logout: { 20: logout20 },
  plus: { 16: plus16, 18: plus18 },
  refresh: { 20: refresh20 },
  users: { 16: users16, 20: users20, 24: users24 },
  x: { 12: x12, 16: x16 },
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
