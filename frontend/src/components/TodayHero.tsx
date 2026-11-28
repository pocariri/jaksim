// Figma TodayHero(8:185). 폰 화면 맨 위 "오늘" 영역. 화면 폭 가득 채운다.
// 파란 배경(위 55%는 accent, 아래로 accent-bright) 위에 흰 글자로 날짜와 목표(화면의 h1),
// 흰 카드에 큰 숫자 둘: 내 누적 벌금(Today.myTotalFine), 오늘 인증한 사람 수 / 전체.
// 흰 글자는 accent 구간에만 놓는다(대비 5.4:1). PC에서는 안쪽 내용만 본문 폭으로 가운데 둔다.
// 벌금 규칙(US7): Figma에는 자리가 없어 이 화면에서 정했다. 내 누적 벌금 숫자 아래 작은 설명 줄에
// "하루 1,000원 · 상한 5,000원"(상한이 없으면 "상한 없음")을 두고, 상한에 닿았으면 그 앞에 "상한 도달" 배지를 둔다.
// 그룹 정보를 아직 못 받았거나 받지 못하면 설명 줄 없이 Figma 그대로 보인다.
import { formatKoreanDate, formatWon } from '../lib/format'
import { CapReachedBadge } from './Badge'

/** 내 누적 벌금 아래에 보일 벌금 규칙(GroupDetail.dailyFine, fineCap) */
export interface FineRule {
  dailyFine: number
  /** 상한이 없으면 null */
  fineCap: number | null
  /** 내 누적 벌금이 상한에 닿았는지 */
  capReached: boolean
}

interface TodayHeroProps {
  /** 오늘 날짜(Today.date) */
  date: string
  goal: string
  myTotalFine: number
  certifiedCount: number
  totalCount: number
  /** 없으면 설명 줄을 그리지 않는다. */
  fineRule?: FineRule
}

export function TodayHero({ date, goal, myTotalFine, certifiedCount, totalCount, fineRule }: TodayHeroProps) {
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
            {fineRule && (
              <dd className="mt-1 flex flex-wrap items-center gap-1 text-xs text-ink-mute">
                {/* 공백은 낭독 때 배지와 문장이 붙어 읽히지 않게 둔다(flex라 화면 간격은 gap이 정한다). */}
                {fineRule.capReached && (
                  <>
                    <CapReachedBadge />{' '}
                  </>
                )}
                {/* 좁은 폭에서는 금액 중간이 아니라 "하루 …원 ·"과 "상한 …" 사이에서 줄을 바꾼다. */}
                <span className="whitespace-nowrap">하루 {formatWon(fineRule.dailyFine)}원 ·</span>{' '}
                <span className="whitespace-nowrap">
                  {fineRule.fineCap === null ? '상한 없음' : `상한 ${formatWon(fineRule.fineCap)}원`}
                </span>
              </dd>
            )}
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
