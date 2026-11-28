// 현황판의 "벌금 순위" 카드(Figma 12:3463, 12:2595). 줄은 RankRow(6:148).
// 순위 · 이름(+ 상한 도달 배지) · 인증 N일 · 누적 벌금. 1위는 연파랑 바탕 + 파랑 숫자(Rank=Top).
// 순서와 순위 숫자는 서버(Board.ranking)가 정한 그대로 쓴다. 상한 도달은 Board.fines에서 같은 사람을 찾아 붙인다.
import type { FineSummary, RankingEntry } from '../api/types'
import { formatWon } from '../lib/format'
import { CapReachedBadge } from './Badge'

interface RankingProps {
  ranking: RankingEntry[]
  fines: FineSummary[]
  className?: string
}

export function Ranking({ ranking, fines, className = '' }: RankingProps) {
  const capReached = new Set(fines.filter((fine) => fine.capReached).map((fine) => fine.membershipId))

  return (
    <section
      aria-labelledby="ranking-title"
      className={`flex min-w-0 flex-col gap-4 rounded-3xl bg-surface p-6 shadow-card ${className}`}
    >
      <div className="flex flex-col gap-1">
        <h2 id="ranking-title" className="text-lg font-bold text-ink">
          벌금 순위
        </h2>
        <p className="text-sm text-ink-sub">인증한 날이 많은 순 · 같으면 벌금이 적은 순</p>
      </div>
      <ol className="flex flex-col">
        {ranking.map((entry) => (
          <RankRow key={entry.membershipId} entry={entry} capReached={capReached.has(entry.membershipId)} />
        ))}
      </ol>
    </section>
  )
}

function RankRow({ entry, capReached }: { entry: RankingEntry; capReached: boolean }) {
  const top = entry.rank === 1
  return (
    <li className={`flex items-center gap-3 rounded-xl px-4 py-3 ${top ? 'bg-accent-soft' : ''}`}>
      <span className={`w-6 shrink-0 text-base font-bold ${top ? 'text-accent' : 'text-ink-sub'}`}>
        {entry.rank}
        <span className="sr-only">위</span>
      </span>
      <span className="flex min-w-0 flex-1 items-center gap-2">
        <span className="truncate text-base font-medium text-ink" title={entry.displayName}>
          {entry.displayName}
        </span>
        {capReached && <CapReachedBadge />}
      </span>
      <span className="shrink-0 text-sm whitespace-nowrap text-ink-sub">인증 {entry.certifiedDays}일</span>
      <span className="min-w-22 shrink-0 text-right text-base font-bold whitespace-nowrap text-ink">
        <span className="sr-only">벌금 </span>
        {formatWon(entry.totalFine)}원
      </span>
    </li>
  )
}
