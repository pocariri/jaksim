// 현황판의 "순위" 카드(Figma 26:2866 Ranking card, 줄은 v2/RankRow 16:256).
// 줄: 순위 · 이니셜 동그라미 · 이름 · 막대 · 인증 N일 · (상한 도달 배지) · 누적 벌금. 높이 40px.
// - 막대 폭 = 인증한 날 수(certifiedDays) / 오늘까지 지난 날 수(오늘 포함). 숫자를 되풀이하므로 화면 낭독기에는 숨긴다.
// - 순서와 순위 숫자는 서버(Board.ranking)가 정한 그대로 쓴다. 상한 도달은 Board.fines에서 같은 사람을 찾아 붙인다.
// - 카드가 좁으면(폰) 막대를 빼고 상한 도달 배지를 이름 옆에 붙인다.
import type { FineSummary, RankingEntry } from '../api/types'
import { ratio } from '../lib/boardStats'
import { formatWon } from '../lib/format'
import { Avatar } from './Avatar'
import { CapReachedBadge } from './Badge'

interface RankingProps {
  ranking: RankingEntry[]
  fines: FineSummary[]
  /** 오늘까지(오늘 포함) 지난 그룹 기간의 날 수 */
  elapsedDays: number
}

// 카드 폭이 440px보다 좁으면 막대를 뺀다(container query @min-[440px]).

export function Ranking({ ranking, fines, elapsedDays }: RankingProps) {
  const capReached = new Set(fines.filter((fine) => fine.capReached).map((fine) => fine.membershipId))

  return (
    <section
      aria-labelledby="ranking-title"
      className="@container flex min-w-0 flex-col gap-3 rounded-2xl border border-line bg-surface p-5"
    >
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <h2 id="ranking-title" className="mr-auto text-lg font-bold text-ink">
          순위
        </h2>
        <p className="text-xs text-ink-sub">
          <span className={`hidden @min-[440px]:inline`}>
            {elapsedDays > 0 ? `막대 = 인증한 날 / 지난 ${elapsedDays}일` : '아직 지난 날이 없어요'}
          </span>
          <span className={`@min-[440px]:hidden`}>인증한 날이 많은 순</span>
        </p>
        <p className="sr-only">인증한 날이 많은 순, 같으면 벌금이 적은 순이에요.</p>
      </div>
      <ol className="flex flex-col">
        {ranking.map((entry) => (
          <RankRow
            key={entry.membershipId}
            entry={entry}
            capReached={capReached.has(entry.membershipId)}
            barRatio={ratio(entry.certifiedDays, elapsedDays)}
          />
        ))}
      </ol>
    </section>
  )
}

function RankRow({ entry, capReached, barRatio }: { entry: RankingEntry; capReached: boolean; barRatio: number }) {
  return (
    <li className="flex h-10 items-center gap-3">
      <span className="w-5 shrink-0 text-center text-sm font-bold text-ink-sub">
        {entry.rank}
        <span className="sr-only">위</span>
      </span>
      <Avatar name={entry.displayName} />
      <span className={`flex min-w-0 flex-1 items-center gap-2 @min-[440px]:w-14 @min-[440px]:flex-none`}>
        <span className="truncate text-sm font-medium text-ink" title={entry.displayName}>
          {entry.displayName}
        </span>
        {capReached && (
          <span className={`@min-[440px]:hidden`}>
            <CapReachedBadge />
          </span>
        )}
      </span>
      <span aria-hidden="true" className={`hidden h-2 min-w-0 flex-1 overflow-hidden rounded-full bg-chart-track @min-[440px]:block`}>
        <span className="block h-full rounded-full bg-accent" style={{ width: `${barRatio * 100}%` }} />
      </span>
      <span className={`shrink-0 text-right text-xs font-medium whitespace-nowrap text-ink-sub @min-[440px]:w-15`}>
        인증 {entry.certifiedDays}일
      </span>
      <span className={`hidden w-17 shrink-0 justify-end @min-[440px]:flex`}>{capReached && <CapReachedBadge />}</span>
      <span className="w-16 shrink-0 text-right text-sm font-bold whitespace-nowrap text-ink">
        <span className="sr-only">벌금 </span>
        {formatWon(entry.totalFine)}원
      </span>
    </li>
  )
}
