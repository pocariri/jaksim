// Figma v2/Avatar(16:211). 이름 첫 글자를 넣는 24px 동그라미. 사진이 아니다.
// 옆에 이름이 늘 함께 있으므로 화면 낭독기에는 숨긴다.

/** 이름의 첫 글자. 한글·영문·이모지 모두 한 글자로 자른다. */
function initialOf(name: string): string {
  return Array.from(name.trim())[0] ?? '?'
}

export function Avatar({ name }: { name: string }) {
  return (
    <span
      aria-hidden="true"
      className="flex size-6 shrink-0 items-center justify-center rounded-full bg-accent-soft text-xs font-bold text-accent"
    >
      {initialOf(name)}
    </span>
  )
}
