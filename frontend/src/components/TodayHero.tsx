// Figma TodayHero(8:185). 폰 화면 맨 위 "오늘" 영역. 화면 폭 가득 채운다.
// 파란 배경(위 55%는 accent, 아래로 accent-bright) 위에 흰 글자로 날짜와 목표(화면의 h1),
// 흰 카드에 큰 숫자 둘: 내 누적 벌금(Today.myTotalFine), 오늘 인증한 사람 수 / 전체.
// 흰 글자는 accent 구간에만 놓는다(대비 5.4:1). PC에서는 안쪽 내용만 본문 폭으로 가운데 둔다.
import { formatKoreanDate, formatWon } from '../lib/format'

interface TodayHeroProps {
  /** 오늘 날짜(Today.date) */
  date: string
  goal: string
  myTotalFine: number
  certifiedCount: number
  totalCount: number
}

export function TodayHero({ date, goal, myTotalFine, certifiedCount, totalCount }: TodayHeroProps) {
  return (
    <div className="w-full bg-linear-to-b from-accent via-accent via-55% to-accent-bright px-4 py-6">
      <div className="mx-auto flex w-full flex-col gap-4 md:max-w-120">
        <div className="flex flex-col gap-1 text-ink-inverse">
          <p className="text-sm font-medium">오늘의 목표 · {formatKoreanDate(date)}</p>
          <h1 className="text-title font-bold break-words">{goal}</h1>
        </div>
        <dl className="flex w-full items-center gap-4 rounded-2xl bg-surface p-4 shadow-card">
          <div className="flex min-w-0 flex-1 flex-col">
            <dt className="text-sm font-medium text-ink-sub">내 누적 벌금</dt>
            <dd className="text-number font-bold break-all text-ink">{formatWon(myTotalFine)}원</dd>
          </div>
          <div aria-hidden="true" className="h-12 w-px shrink-0 bg-line" />
          <div className="flex min-w-0 flex-1 flex-col">
            <dt className="text-sm font-medium text-ink-sub">오늘 인증</dt>
            <dd className="text-number font-bold whitespace-nowrap text-ink">
              <span aria-hidden="true">
                {certifiedCount} / {totalCount}명
              </span>
              <span className="sr-only">
                {totalCount}명 중 {certifiedCount}명
              </span>
            </dd>
          </div>
        </dl>
      </div>
    </div>
  )
}
