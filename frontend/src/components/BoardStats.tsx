// 현황판의 숫자 카드 4장(Figma 26:2571 Stats). 오늘 인증(고리) · 모인 기금(날짜별 막대) · 상한 도달(사람별 막대) · 진행(하루 한 칸 눈금).
// 카드: 흰 바탕, 1px 테두리(그림자 없음), 둥글기 16px, 안쪽 20px/16px. 왼쪽 글(제목 · 큰 숫자 · 알약), 오른쪽 차트.
// 숫자와 차트는 모두 Board 응답에서 계산한다(lib/boardStats.ts). 계산식은 각 카드 위에 적었다.
// 차트가 숫자를 되풀이할 뿐이면 화면 낭독기에는 숨기고, 숫자에 없는 내용(날짜별 정산 금액)은 글로 따로 읽어 준다.
// 배치: 본문 폭이 넓으면 한 줄에 4장(간격 16px), 좁으면 2장, 더 좁으면(폰) 1장씩.
import type { ReactNode } from 'react'
import type { Board } from '../api/types'
import {
  activeLedgerCount,
  dailyFineTotals,
  progressStat,
  ratio,
  todayStat,
} from '../lib/boardStats'
import { formatKoreanDate, formatPeriod, formatWon } from '../lib/format'
import { Icon } from './Icon'

/** 미니 차트의 높이(px) */
const CHART_HEIGHT = 56

export function BoardStats({ board }: { board: Board }) {
  return (
    <section aria-label="요약">
      <dl className="grid grid-cols-1 gap-4 @min-[560px]:grid-cols-2 @min-[1040px]:grid-cols-4">
        <TodayCard board={board} />
        <FundCard board={board} />
        <CapCard board={board} />
        <ProgressCard board={board} />
      </dl>
    </section>
  )
}

// ---------- 카드 틀 ----------

interface StatCardProps {
  icon: 'camera' | 'coin' | 'alert' | 'calendar'
  title: string
  number: string
  unit?: string
  /** 숫자와 단위를 이어 읽으면 어색할 때 화면 낭독기가 대신 읽을 글 */
  srValue?: string
  pill: string
  chart: ReactNode
}

function StatCard({ icon, title, number, unit, srValue, pill, chart }: StatCardProps) {
  return (
    // dl 안의 묶음(div)에는 dt·dd만 둘 수 있어서, 글 세 줄과 차트를 격자로 나란히 놓는다(왼쪽 글, 오른쪽 차트).
    <div className="grid min-w-0 grid-cols-[auto_minmax(0,1fr)] items-center gap-x-3 gap-y-2 rounded-2xl border border-line bg-surface px-5 py-4">
      <dt className="col-start-1 flex items-center gap-2 text-sm font-medium whitespace-nowrap text-ink-sub">
        <Icon name={icon} size={20} className="text-accent" />
        {title}
      </dt>
      <dd className="col-start-1 flex items-baseline gap-1 whitespace-nowrap">
        <span aria-hidden={srValue ? true : undefined} className="text-number font-bold text-accent">
          {number}
        </span>
        {unit && (
          <span aria-hidden={srValue ? true : undefined} className="text-sm font-medium text-ink-sub">
            {unit}
          </span>
        )}
        {srValue && <span className="sr-only">{srValue}</span>}
      </dd>
      <dd className="col-start-1 justify-self-start rounded-full bg-accent-soft px-2 py-1 text-xs font-bold whitespace-nowrap text-accent">
        {pill}
      </dd>
      {/* 막대가 많으면(긴 기간) 막대의 가장 작은 폭이 남은 자리보다 넓어질 수 있다. 큰 숫자 위로 넘쳐 겹치지 않게
          차트 자리 밖은 잘라 낸다(오른쪽 정렬이라 최근 쪽이 남는다). 차트는 꾸밈이고 같은 내용을 글로 읽어 준다. */}
      <dd className="col-start-2 row-span-3 row-start-1 flex min-w-0 justify-end overflow-hidden">{chart}</dd>
    </div>
  )
}

// ---------- 오늘 인증 ----------
// 숫자: 오늘 칸이 CERTIFIED인 사람 수 / 오늘 대상인 사람 수(오늘 칸이 NOT_APPLICABLE·EXEMPT인 사람은 뺀다).
// 고리: 같은 비율. 알약: "아직 n명"(대상 - 인증). 오늘이 기간 밖이면 숫자 대신 "–"와 기간 안내.

function TodayCard({ board }: { board: Board }) {
  const { inPeriod, certified, target } = todayStat(board)
  const progress = progressStat(board)

  if (!inPeriod) {
    const pill = progress.stage === 'before' ? '아직 시작 전이에요' : '기간이 끝났어요'
    return (
      <StatCard
        icon="camera"
        title="오늘 인증"
        number="–"
        srValue="오늘은 그룹 기간이 아니에요"
        pill={pill}
        chart={<Ring value={null} />}
      />
    )
  }

  const left = target - certified
  return (
    <StatCard
      icon="camera"
      title="오늘 인증"
      number={String(certified)}
      unit={`/ ${target}명`}
      srValue={
        target === 0
          ? '오늘 인증할 사람이 없어요'
          : `오늘 인증할 ${target}명 중 ${certified}명 인증, ${Math.round(ratio(certified, target) * 100)}%`
      }
      pill={target === 0 ? '오늘 대상 없음' : left > 0 ? `아직 ${left}명` : '모두 인증했어요'}
      chart={<Ring value={target === 0 ? null : ratio(certified, target)} />}
    />
  )
}

/** 72px 고리(Figma Ring: 바탕 chart/neutral, 진행 brand/primary, 가운데 퍼센트). value가 null이면 빈 고리에 "–". */
function Ring({ value }: { value: number | null }) {
  const size = 72
  const stroke = 8.64
  const radius = (size - stroke) / 2
  const length = 2 * Math.PI * radius
  return (
    <span aria-hidden="true" className="relative flex size-18 shrink-0 items-center justify-center">
      <svg width={size} height={size} viewBox={`0 0 ${size} ${size}`} className="absolute inset-0 -rotate-90">
        <circle cx={size / 2} cy={size / 2} r={radius} fill="none" strokeWidth={stroke} className="stroke-chart" />
        {value !== null && value > 0 && (
          <circle
            cx={size / 2}
            cy={size / 2}
            r={radius}
            fill="none"
            strokeWidth={stroke}
            strokeDasharray={`${length * value} ${length}`}
            className="stroke-accent"
          />
        )}
      </svg>
      <span className="relative text-sm font-bold text-ink">
        {value === null ? '–' : `${Math.round(value * 100)}%`}
      </span>
    </span>
  )
}

// ---------- 모인 기금 ----------
// 숫자: Board.fund. 막대: 시작일~오늘의 날짜별로 ledger에서 취소되지 않은 금액의 합(가장 큰 날 = 56px, 0원인 날은 3px 회색).
// 알약: "정산 n건"(취소되지 않은 건수).

function FundCard({ board }: { board: Board }) {
  const days = dailyFineTotals(board)
  const max = Math.max(0, ...days.map((day) => day.amount))
  const withFine = days.filter((day) => day.amount > 0)
  const count = activeLedgerCount(board)

  return (
    <StatCard
      icon="coin"
      title="모인 기금"
      number={formatWon(board.fund)}
      unit="원"
      pill={`정산 ${count}건`}
      chart={
        <>
          <Bars count={days.length} width={5} gap={2}>
            {days.map((day) => (
              <span
                key={day.date}
                className={`min-w-0.5 flex-1 rounded-xs ${day.amount > 0 ? 'bg-accent' : 'bg-chart'}`}
                style={{
                  maxWidth: 5,
                  height: day.amount > 0 ? Math.max(4, Math.round(CHART_HEIGHT * ratio(day.amount, max))) : 3,
                }}
              />
            ))}
          </Bars>
          <p className="sr-only">
            {withFine.length === 0
              ? '날짜별 정산 금액: 아직 정산된 금액이 없어요.'
              : `날짜별 정산 금액(취소된 것 빼고): ${withFine
                  .map((day) => `${formatKoreanDate(day.date)} ${formatWon(day.amount)}원`)
                  .join(', ')}.`}
          </p>
        </>
      }
    />
  )
}

// ---------- 상한 도달 ----------
// 숫자: fines에서 capReached인 사람 수 / 구성원 수. 막대: 사람별 totalFine / fineCap(세로, 아래부터 채움).
// 알약: "상한 n원". 상한이 없는 그룹(fineCap null)은 아무도 닿을 수 없으므로 "0 / n명", 알약 "상한 없음", 막대 없음.

function CapCard({ board }: { board: Board }) {
  const { fines, group } = board
  const cap = group.fineCap
  const reached = fines.filter((fine) => fine.capReached).length
  const people = fines.length

  return (
    <StatCard
      icon="alert"
      title="상한 도달"
      number={String(reached)}
      unit={`/ ${people}명`}
      srValue={cap === null ? `상한이 없는 그룹이에요` : `${people}명 중 ${reached}명이 상한에 닿았어요`}
      pill={cap === null ? '상한 없음' : `상한 ${formatWon(cap)}원`}
      chart={
        cap !== null && (
          <Bars count={people} width={8} gap={4}>
            {fines.map((fine) => (
              <span
                key={fine.membershipId}
                className="relative h-full min-w-0.5 flex-1 overflow-hidden rounded-xs bg-chart"
                style={{ maxWidth: 8 }}
              >
                <span
                  className="absolute inset-x-0 bottom-0 bg-accent"
                  style={{ height: `${ratio(fine.totalFine, cap) * 100}%` }}
                />
              </span>
            ))}
          </Bars>
        )
      }
    />
  )
}

// ---------- 진행 ----------
// 숫자: dates에서 오늘이 몇 번째 날인지 / 전체 일수. 시작 전이면 0, 끝난 뒤면 전체 일수.
// 눈금: 하루 한 칸. 지난 날과 오늘은 파랑, 오늘만 길게(56px), 오지 않은 날은 회색. 알약: 기간 "11.17 ~ 12.08".

function ProgressCard({ board }: { board: Board }) {
  const { stage, day, total } = progressStat(board)
  const { group } = board
  const stageText = stage === 'before' ? '아직 시작 전' : stage === 'after' ? '기간이 끝남' : `${total}일 중 ${day}일째`

  return (
    <StatCard
      icon="calendar"
      title="진행"
      number={String(day)}
      unit={`/ ${total}일`}
      srValue={`${stageText}. 기간 ${formatKoreanDate(group.startDate)}부터 ${formatKoreanDate(group.endDate)}까지`}
      pill={formatPeriod(group.startDate, group.endDate)}
      chart={
        <Bars count={total} width={3} gap={2}>
          {board.dates.map((date, index) => {
            const isToday = stage === 'during' && index === day - 1
            const passed = index < day
            return (
              <span
                key={date}
                className={`min-w-px flex-1 rounded-[1px] ${passed ? 'bg-accent' : 'bg-chart'}`}
                style={{ maxWidth: 3, height: isToday ? CHART_HEIGHT : 36 }}
              />
            )
          })}
        </Bars>
      }
    />
  )
}

/**
 * 미니 차트 틀: 높이 56px, 아래쪽 정렬. 폭은 (막대 폭 + 간격) × 개수까지 쓰고, 카드가 좁으면 막대가 가늘어진다.
 * 차트는 숫자를 되풀이하거나(진행, 상한) 글로 따로 읽어 주므로(기금) 화면 낭독기에는 숨긴다.
 */
function Bars({ count, width, gap, children }: { count: number; width: number; gap: number; children: ReactNode }) {
  if (count === 0) return null
  return (
    <span
      aria-hidden="true"
      className="flex w-full items-end justify-end"
      style={{ height: CHART_HEIGHT, gap, maxWidth: count * (width + gap) - gap }}
    >
      {children}
    </span>
  )
}
