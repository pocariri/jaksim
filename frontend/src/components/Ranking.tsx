// 현황판의 "순위" 카드(Figma 26:2866 Ranking card, 줄은 v2/RankRow 16:256).
// 줄: 순위 · 이니셜 동그라미 · 이름 · 막대 · 인증 N일 · (상한 도달 배지) · 누적 벌금. 높이 40px.
// - 막대 폭 = 인증한 날 수(certifiedDays) / 오늘까지 지난 날 수(오늘 포함). 숫자를 되풀이하므로 화면 낭독기에는 숨긴다.
// - 순서와 순위 숫자는 서버(Board.ranking)가 정한 그대로 쓴다. 상한 도달은 Board.fines에서 같은 사람을 찾아 붙인다.
// - 카드가 좁으면(폰) 막대를 빼고, 이름에 자리를 더 주려고 상한 도달 배지는 이름 옆에, "인증 N일"은 이름 아래에 둔다.
// - 이름(12자까지)은 자르지 않는다. 줄들은 한 격자(subgrid)를 나눠 써서 이름 열은 가장 긴 이름만큼 넓어지고
//   막대가 남은 폭을 쓴다(막대는 48px까지 줄어든다). 그래도 모자라면 이름이 줄을 바꾼다.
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
// 열: 순위 20 · 이니셜 24 · 이름 · (막대) · 인증 N일 · (상한 도달) · 누적 벌금. 열 간격 12px.
const ROWS =
  'grid grid-cols-[1.25rem_1.5rem_minmax(0,1fr)_auto] gap-x-3 @min-[440px]:grid-cols-[1.25rem_1.5rem_minmax(3.5rem,max-content)_minmax(3rem,1fr)_auto_auto_auto]'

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
      <ol className={ROWS}>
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
    <li className="col-span-full grid min-h-10 grid-cols-subgrid items-center py-1">
      <span className="text-center text-sm font-bold text-ink-sub">
        {entry.rank}
        <span className="sr-only">위</span>
      </span>
      <Avatar name={entry.displayName} />
      <span className="flex min-w-0 flex-col">
        <span className="flex min-w-0 flex-wrap items-center gap-x-2 gap-y-1">
          <span className="min-w-0 text-sm font-medium [overflow-wrap:anywhere] text-ink">{entry.displayName}</span>
          {capReached && (
            <span className={`@min-[440px]:hidden`}>
              <CapReachedBadge />
            </span>
          )}
        </span>
        <span className="text-xs font-medium text-ink-sub @min-[440px]:hidden">인증 {entry.certifiedDays}일</span>
      </span>
      <span aria-hidden="true" className={`hidden h-2 min-w-0 overflow-hidden rounded-full bg-chart-track @min-[440px]:block`}>
        <span className="block h-full rounded-full bg-accent" style={{ width: `${barRatio * 100}%` }} />
      </span>
      <span className="hidden text-right text-xs font-medium whitespace-nowrap text-ink-sub @min-[440px]:block">
        인증 {entry.certifiedDays}일
      </span>
      <span className={`hidden justify-end @min-[440px]:flex`}>{capReached && <CapReachedBadge />}</span>
      <span className="min-w-16 text-right text-sm font-bold whitespace-nowrap text-ink">
        <span className="sr-only">벌금 </span>
        {formatWon(entry.totalFine)}원
      </span>
    </li>
  )
}
