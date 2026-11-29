// 현황판의 "순위" 카드(Figma V12 시안 69:7623, 줄은 v7/RankRow 50:600).
// 제목 + 부제("막대 = 인증한 날 / 지난 n일"). 줄: 순위 동그라미 · 이름 · 막대 · "n일" · (상한 알약) · 누적 벌금. 높이 44px, 간격 8px.
// - 순위 동그라미 24px: 1위는 accent/subtle, 나머지는 cell/done-bg. 숫자는 12 Bold 짙은 글자.
// - 막대: 높이 10px, 바탕 neutral/bar, 채움 neutral/dark. 폭 = 인증한 날 수(certifiedDays) / 오늘까지 지난 날 수(오늘 포함).
//   숫자를 되풀이하므로 화면 낭독기에는 숨긴다.
// - 순서와 순위 숫자는 서버(Board.ranking)가 정한 그대로 쓴다. 상한 도달은 Board.fines에서 같은 사람을 찾아 붙인다.
// - 이름(12자까지)은 자르지 않는다. 줄들은 한 격자(subgrid)를 나눠 써서 이름 열은 44px부터 가장 긴 이름만큼 넓어지고
//   막대가 남은 폭을 쓴다(막대는 32px까지 줄어든다). 그래도 모자라면 이름이 줄을 바꾼다.
// - 사람이 많으면 카드 안에서 스크롤한다. 넓은 화면(벤토 배치)에서는 카드 높이에 맞추고, 쌓인 배치에서는 600px까지만 늘어난다.
import type { FineSummary, RankingEntry } from '../api/types'
import { ratio } from '../lib/boardStats'
import { formatWon } from '../lib/format'
import { CapReachedBadge } from './Badge'
import { BOARD_CARD } from './BoardStats'

interface RankingProps {
  ranking: RankingEntry[]
  fines: FineSummary[]
  /** 오늘까지(오늘 포함) 지난 그룹 기간의 날 수 */
  elapsedDays: number
  className?: string
}

// 열: 순위 24 · 이름 · 막대 · n일 32 · 벌금(상한 알약 + 금액, 100px부터). 열 간격 8px.
const ROWS = 'grid grid-cols-[1.5rem_minmax(2.75rem,max-content)_minmax(2rem,1fr)_minmax(2rem,auto)_minmax(6.25rem,auto)] gap-x-2 gap-y-2'

export function Ranking({ ranking, fines, elapsedDays, className = '' }: RankingProps) {
  const capReached = new Set(fines.filter((fine) => fine.capReached).map((fine) => fine.membershipId))

  return (
    <section aria-labelledby="ranking-title" className={`${BOARD_CARD} gap-4 bg-surface ${className}`}>
      <div className="flex flex-col gap-1">
        <h2 id="ranking-title" className="text-card-title font-medium text-ink">
          순위
        </h2>
        <p className="text-xs text-ink-sub">
          {elapsedDays > 0 ? `막대 = 인증한 날 / 지난 ${elapsedDays}일` : '아직 지난 날이 없어요'}
        </p>
        <p className="sr-only">인증한 날이 많은 순, 같으면 벌금이 적은 순이에요.</p>
      </div>
      {/* 넓은 배치(본문 1180px 이상, BoardPage의 BENTO_WIDE)에서는 목록을 카드의 남은 높이에 띄워 두고 그 안에서 스크롤한다. */}
      <div className="relative min-w-0 @min-[1180px]:flex-1">
        <div
          role="region"
          aria-labelledby="ranking-title"
          tabIndex={0}
          className="max-h-150 overflow-y-auto rounded-lg @min-[1180px]:absolute @min-[1180px]:inset-0 @min-[1180px]:max-h-none"
        >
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
        </div>
      </div>
    </section>
  )
}

function RankRow({ entry, capReached, barRatio }: { entry: RankingEntry; capReached: boolean; barRatio: number }) {
  return (
    <li className="col-span-full grid min-h-11 grid-cols-subgrid items-center">
      <span
        className={`flex size-6 items-center justify-center rounded-full text-xs font-bold text-ink ${
          entry.rank === 1 ? 'bg-sage' : 'bg-done-soft'
        }`}
      >
        {entry.rank}
        <span className="sr-only">위</span>
      </span>
      <span className="min-w-0 text-sm font-medium [overflow-wrap:anywhere] text-ink">{entry.displayName}</span>
      <span aria-hidden="true" className="block h-2.5 min-w-0 overflow-hidden rounded-full bg-neutral">
        <span className="block h-full rounded-[5px] bg-ink" style={{ width: `${barRatio * 100}%` }} />
      </span>
      <span className="text-right text-sm font-medium whitespace-nowrap text-ink">
        <span className="sr-only">인증 </span>
        {entry.certifiedDays}일
      </span>
      <span className="flex items-center justify-end gap-2">
        {capReached && <CapReachedBadge pill />}
        <span className="text-right text-sm whitespace-nowrap text-ink-sub">
          <span className="sr-only">벌금 </span>
          {formatWon(entry.totalFine)}원
        </span>
      </span>
    </li>
  )
}
