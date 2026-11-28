// 창(사진 크게 보기, 확인 창)이 같이 쓰는 도우미.
// - useModalLayer: 창이 떠 있는 동안 창 뒤(body의 다른 자식)를 inert로 두고 스크롤을 막는다.
//   창이 겹쳐 뜨면(사진 창 위의 반려 확인 창) 위의 창이 아래 창까지 inert로 두고, 닫힐 때 자기가 건 것만 푼다.
// - trapTab: Tab·Shift+Tab이 창 안에서만 돌게 한다.
import { useEffect, type KeyboardEvent, type RefObject } from 'react'

const FOCUSABLE = 'a[href], button:not([disabled]), input:not([disabled]), [tabindex]:not([tabindex="-1"])'

/**
 * layerRef는 document.body 바로 아래에 붙는 창의 맨 바깥 요소(막)다.
 * 마운트되면 body의 다른 자식을 inert로 두고 body 스크롤을 막는다. 언마운트되면 되돌린다.
 */
export function useModalLayer(layerRef: RefObject<HTMLElement | null>): void {
  useEffect(() => {
    const layer = layerRef.current
    const madeInert: Element[] = []
    for (const child of Array.from(document.body.children)) {
      if (child === layer || child.hasAttribute('inert')) continue
      child.setAttribute('inert', '')
      madeInert.push(child)
    }
    const { overflow } = document.body.style
    document.body.style.overflow = 'hidden'
    return () => {
      for (const child of madeInert) child.removeAttribute('inert')
      document.body.style.overflow = overflow
    }
  }, [layerRef])
}

/** 창의 onKeyDown에서 부른다. Tab이 창 밖으로 나가지 않게 처음과 끝을 잇는다. */
export function trapTab(event: KeyboardEvent<HTMLElement>, container: HTMLElement | null): void {
  if (event.key !== 'Tab' || !container) return
  const focusable = Array.from(container.querySelectorAll<HTMLElement>(FOCUSABLE))
  if (focusable.length === 0) {
    event.preventDefault()
    return
  }
  const first = focusable[0]
  const last = focusable[focusable.length - 1]
  const active = document.activeElement
  if (event.shiftKey && (active === first || !container.contains(active))) {
    event.preventDefault()
    last.focus()
  } else if (!event.shiftKey && (active === last || !container.contains(active))) {
    event.preventDefault()
    first.focus()
  }
}
