// Figma v6/Avatar. 이름 첫 글자를 넣는 24px 동그라미. 사진이 아니다.
// 기본은 cell/future 바탕 + 짙은 글자(현황판 표), dark는 neutral/dark 바탕 + 흰 글자(상한 도달 카드, 사진 크게 보기).
// 옆에 이름이 늘 함께 있으므로 화면 낭독기에는 숨긴다.

/** 이름의 첫 글자. 한글·영문·이모지 모두 한 글자로 자른다. */
function initialOf(name: string): string {
  return Array.from(name.trim())[0] ?? '?'
}

export function Avatar({ name, dark = false }: { name: string; dark?: boolean }) {
  return (
    <span
      aria-hidden="true"
      className={`flex size-6 shrink-0 items-center justify-center rounded-full text-xs font-bold ${
        dark ? 'bg-ink text-ink-inverse' : 'bg-cell-future text-ink'
      }`}
    >
      {initialOf(name)}
    </span>
  )
}
