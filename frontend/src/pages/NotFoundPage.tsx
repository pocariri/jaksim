import { Link } from 'react-router'

export default function NotFoundPage() {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center gap-4 px-4 py-16 text-center">
      <h1 className="text-title font-bold">페이지를 찾을 수 없어요</h1>
      <p className="text-sm text-ink-sub">주소가 바뀌었거나 없는 페이지예요.</p>
      <Link
        to="/groups"
        className="inline-flex h-13 items-center rounded-full bg-accent px-6 text-base font-bold text-ink-inverse active:bg-accent-pressed"
      >
        내 그룹으로 가기
      </Link>
    </div>
  )
}
