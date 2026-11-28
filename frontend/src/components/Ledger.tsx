// 현황판의 "정산 내역" 카드(Figma 12:3500, 12:2723). 줄은 LedgerRow(7:442).
// 날짜 · 이름 · 사유 배지(미인증/반려) · 금액. 취소된 줄은 지우지 않고 "취소(면제)" 배지와 흐린 금액(취소선)으로 남긴다.
// 순서는 서버가 내려 준 그대로(최신순). 길면 카드 안에서 스크롤한다. 없으면 빈 상태 문장을 보여 준다.
import type { LedgerEntry } from '../api/types'
import { formatMonthDayWeekday, formatWon } from '../lib/format'
import { CancelledBadge, DayStatusBadge } from './Badge'
import { EmptyState } from './EmptyState'

interface LedgerProps {
  ledger: LedgerEntry[]
  /**
   * fill: 카드 높이를 옆 카드(벌금 순위)에 맞추고 목록은 그 안에서 스크롤한다(20명 크기 배치).
   * limit: 카드 높이를 목록에 맞추되 정해 둔 높이를 넘으면 스크롤한다(5명 크기 배치, 폭 가득).
   */
  scroll: 'fill' | 'limit'
  className?: string
}

export function Ledger({ ledger, scroll, className = '' }: LedgerProps) {
  const fill = scroll === 'fill' && ledger.length > 0

  return (
    <section
      aria-labelledby="ledger-title"
      className={`flex min-w-0 flex-col gap-4 rounded-3xl bg-surface p-6 shadow-card ${className}`}
    >
      <div className="flex flex-col gap-1">
        <h2 id="ledger-title" className="text-lg font-bold text-ink">
          정산 내역
        </h2>
        <p className="text-sm text-ink-sub">최신순 · 전체 {ledger.length}건</p>
      </div>

      {ledger.length === 0 ? (
        <EmptyState
          titleAs="h3"
          title="아직 정산 내역이 없어요"
          description="매일 자정이 지나면 전날 인증하지 않은 사람에게 벌금이 붙고 여기에 남아요."
        />
      ) : (
        // fill일 때 목록은 카드 높이에 들어가지 않게 띄워 두고(absolute) 남은 높이만큼만 차지한다.
        <div className={fill ? 'relative min-h-80 flex-1' : ''}>
          <div
            role="region"
            aria-labelledby="ledger-title"
            tabIndex={0}
            className={`overflow-y-auto rounded-xl ${fill ? 'absolute inset-0' : 'relative max-h-150'}`}
          >
            <ul className="flex flex-col">
              {ledger.map((entry) => (
                <LedgerRow key={entry.fineId} entry={entry} />
              ))}
            </ul>
          </div>
        </div>
      )}
    </section>
  )
}

function LedgerRow({ entry }: { entry: LedgerEntry }) {
  return (
    <li className="flex items-center gap-3 border-b border-line px-4 py-3">
      <span className="w-20 shrink-0 text-sm whitespace-nowrap text-ink-sub">{formatMonthDayWeekday(entry.date)}</span>
      {/* 좁은 화면에서는 이름과 배지가 줄을 바꾼다(이름이나 배지가 잘리지 않게). */}
      <span className="flex min-w-0 flex-1 flex-wrap items-center gap-x-2 gap-y-1">
        <span className="max-w-full truncate text-sm font-medium text-ink" title={entry.displayName}>
          {entry.displayName}
        </span>
        <DayStatusBadge status={entry.reason} />
        {entry.cancelled && <CancelledBadge />}
      </span>
      <span
        className={`min-w-22 shrink-0 text-right text-base font-bold whitespace-nowrap ${
          entry.cancelled ? 'text-ink-mute line-through' : 'text-ink'
        }`}
      >
        {formatWon(entry.amount)}원{entry.cancelled && <span className="sr-only"> (취소됨)</span>}
      </span>
    </li>
  )
}
