// Figma v3/TodayHero(30:1288)를 V12로(76:8942 폰, 76:8286 PC). 오늘 인증 화면 맨 위 "오늘" 영역. 흰 카드(테두리·그림자 없음, 둥글기 28px).
// 안쪽 폰 16px · PC 28px, 항목 간격 16px. 위에 날짜 줄(14 Medium, 보조 글자색)과 목표(22 Bold, 화면의 h1), 가운데 1px 구분선(border/card),
// 아래에 두 숫자(28 Light, 짙은 글자)를 반씩: 내 누적 벌금(Today.myTotalFine), 오늘 인증한 사람 수 / 전체.
// 벌금 숫자 아래 규칙 줄(12px): "하루 1,000원 · 상한 5,000원"(상한이 없으면 "상한 없음"). 상한에 닿으면 그 앞에 "상한 도달" 배지.
// 그룹 정보를 아직 못 받았거나 받지 못하면 규칙 줄 없이 보인다.
import { Fragment } from 'react'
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
  /** 없으면 규칙 줄을 그리지 않는다. */
  fineRule?: FineRule
}

export function TodayHero({ date, goal, myTotalFine, certifiedCount, totalCount, fineRule }: TodayHeroProps) {
  return (
    <div className="flex w-full flex-col gap-4 rounded-card bg-surface p-4 md:p-7">
      <div className="flex flex-col gap-1">
        <p className="text-sm font-medium text-ink-sub">오늘의 목표 · {formatKoreanDate(date)}</p>
        <h1 className="text-title font-bold break-words text-ink">{goal}</h1>
      </div>
      <div aria-hidden="true" className="h-px w-full bg-line" />
      <dl className="flex w-full items-start gap-4">
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <dt className="text-sm font-medium text-ink-sub">내 누적 벌금</dt>
          {/* 큰 금액이 좁은 폭(320px)에서 숫자 중간("9,999,00 / 0원")이 아니라 쉼표 뒤나 "원" 앞에서 줄을 바꾸게 한다. */}
          <dd className="text-number font-light [overflow-wrap:anywhere] text-ink">
            {formatWon(myTotalFine)
              .split(',')
              .map((part, index) => (
                <Fragment key={index}>
                  {index > 0 && (
                    <>
                      ,<wbr />
                    </>
                  )}
                  {part}
                </Fragment>
              ))}
            원
          </dd>
          {fineRule && (
            // Figma처럼 한 줄로 두고, 오른쪽 열의 빈 자리(숫자 아래)까지 쓸 수 있게 한다(최대: 카드 안쪽 폭 = 열 폭 × 2 + 간격 16px).
            // 그래도 넘치면(아주 큰 금액) 줄을 바꾼다.
            <dd className="flex w-max max-w-[calc(200%+1rem)] flex-wrap items-center gap-1 text-xs text-ink-sub">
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
        <div className="flex min-w-0 flex-1 flex-col gap-1">
          <dt className="text-sm font-medium text-ink-sub">오늘 인증</dt>
          <dd className="text-number font-light whitespace-nowrap text-ink">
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
  )
}
