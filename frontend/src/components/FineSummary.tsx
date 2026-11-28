// 현황판의 숫자 카드 4개(Figma 12:3172, StatCard 6:51 Size=Large).
// 모인 기금(Tone=Emphasis, 파랑) · 오늘 인증 n / 전체 · 하루 벌금(상한은 설명 줄) · 상한 도달 n명.
// PC(1024px 이상)는 한 줄에 4개(간격 16px), 그보다 좁으면 2개, 폰은 1개씩 놓는다.
import type { Board, GroupPhase } from '../api/types'
import { formatKoreanDate, formatWon } from '../lib/format'

/** 오늘 인증 카드의 설명 줄. Figma에는 기간 중(ACTIVE)만 있고 나머지는 이 화면에서 정했다. */
function todayCaption(phase: GroupPhase, today: string): string {
  switch (phase) {
    case 'ACTIVE':
      return `${formatKoreanDate(today)} · 자정까지 올릴 수 있어요`
    case 'UPCOMING':
      return '아직 그룹 기간이 시작되지 않았어요'
    case 'GRACE':
    case 'CLOSED':
      return '그룹 기간이 끝났어요'
  }
}

export function FineSummary({ board }: { board: Board }) {
  const { group, rows, fines, fund, today } = board
  const certifiedToday = rows.filter((row) =>
    row.days.some((day) => day.date === today && day.status === 'CERTIFIED'),
  ).length
  const capReachedCount = fines.filter((fine) => fine.capReached).length

  return (
    <section aria-label="요약">
      <dl className="grid grid-cols-1 gap-4 sm:grid-cols-2 lg:grid-cols-4">
        <StatCard
          tone="emphasis"
          title="모인 기금"
          number={formatWon(fund)}
          unit="원"
          caption={`${rows.length}명의 누적 벌금 합계`}
        />
        <StatCard
          title="오늘 인증"
          number={String(certifiedToday)}
          unit={`/ ${rows.length}명`}
          srValue={`${rows.length}명 중 ${certifiedToday}명`}
          caption={todayCaption(group.phase, today)}
        />
        <StatCard
          title="하루 벌금"
          number={formatWon(group.dailyFine)}
          unit="원"
          caption={group.fineCap === null ? '상한 없음' : `한 사람 상한 ${formatWon(group.fineCap)}원`}
        />
        <StatCard
          title="상한 도달"
          number={String(capReachedCount)}
          unit="명"
          caption={group.fineCap === null ? '상한이 없는 그룹이에요' : '누적 벌금이 상한에 닿은 사람'}
        />
      </dl>
    </section>
  )
}

interface StatCardProps {
  title: string
  number: string
  unit: string
  caption: string
  /** Emphasis: 파랑 바탕 흰 글자. 한 화면에 하나만 쓴다. */
  tone?: 'default' | 'emphasis'
  /** 숫자와 단위를 붙여 읽으면 어색할 때 화면 낭독기가 대신 읽을 글 */
  srValue?: string
}

/** Figma StatCard(6:51) Size=Large: 제목 + 큰 숫자(40px)와 단위 + 설명 줄 */
function StatCard({ title, number, unit, caption, tone = 'default', srValue }: StatCardProps) {
  const emphasis = tone === 'emphasis'
  return (
    <div
      className={`flex min-w-0 flex-col gap-1 rounded-3xl p-6 shadow-card ${
        emphasis ? 'bg-accent text-ink-inverse' : 'bg-surface'
      }`}
    >
      <dt className={`text-sm font-medium ${emphasis ? '' : 'text-ink-sub'}`}>{title}</dt>
      <dd className={`flex flex-wrap items-baseline gap-x-1 font-bold ${emphasis ? '' : 'text-ink'}`}>
        <span aria-hidden={srValue ? true : undefined} className="text-display break-all">
          {number}
        </span>
        <span aria-hidden={srValue ? true : undefined} className="text-lg">
          {unit}
        </span>
        {srValue && <span className="sr-only">{srValue}</span>}
      </dd>
      <dd className={`text-xs ${emphasis ? '' : 'text-ink-mute'}`}>{caption}</dd>
    </div>
  )
}
