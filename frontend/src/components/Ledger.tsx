// 현황판의 "정산 내역" 카드(Figma 26:2876 Ledger card, 줄은 v2/LedgerRow 16:302).
// 열 머리(날짜 · 이름 · 사유 · 금액) + 촘촘한 줄(높이 36px, 아래 구분선). 사유는 배지(미인증/반려).
// 취소된 줄은 지우지 않고 "취소(면제)" 배지와 흐린 금액(취소선)으로 남긴다.
// 이름(12자까지)은 자르지 않는다. 목록 폭이 400px 이상이면 이름은 한 줄로 두고 사유 배지가 줄을 바꾸며,
// 그보다 좁으면(폰) 날짜의 요일을 빼서 이름 자리를 넓히고, 그래도 넘치면 이름도 줄을 바꾼다(줄 높이는 36px부터 늘어난다).
// 순서는 서버가 내려 준 그대로(최신순). 길면 카드 안에서 스크롤하고 열 머리는 위에 남는다. 없으면 빈 상태 문장을 보여 준다.
// 높이: 본문이 넓어 순위 카드와 나란히 놓일 때는 순위 카드 높이에 맞추고, 좁아 차례로 쌓일 때는 정해 둔 높이(600px)까지만 늘어난다.
import type { LedgerEntry } from '../api/types'
import { formatMonthDay, formatWeekday, formatWon } from '../lib/format'
import { CancelledBadge, DayStatusBadge } from './Badge'
import { EmptyState } from './EmptyState'

export function Ledger({ ledger }: { ledger: LedgerEntry[] }) {
  return (
    <section
      aria-labelledby="ledger-title"
      className="flex min-w-0 flex-col gap-3 rounded-2xl border border-line bg-surface p-5"
    >
      <div className="flex flex-wrap items-center gap-x-3 gap-y-1">
        <h2 id="ledger-title" className="mr-auto text-lg font-bold text-ink">
          정산 내역
        </h2>
        <p className="text-xs text-ink-sub">전체 {ledger.length}건 · 최신순</p>
      </div>

      {ledger.length === 0 ? (
        <EmptyState
          titleAs="h3"
          title="아직 정산 내역이 없어요"
          description="매일 자정이 지나면 전날 인증하지 않은 사람에게 벌금이 붙고 여기에 남아요."
        />
      ) : (
        // 나란히 놓일 때 목록은 카드 높이에 들어가지 않게 띄워 두고(absolute) 남은 높이만큼만 차지한다.
        <div className="@min-[1000px]:relative @min-[1000px]:min-h-54.5 @min-[1000px]:flex-1">
          <div
            role="region"
            aria-labelledby="ledger-title"
            tabIndex={0}
            className="@container/ledger relative max-h-150 overflow-y-auto rounded-lg @min-[1000px]:absolute @min-[1000px]:inset-0 @min-[1000px]:max-h-none"
          >
            <table className="w-full border-separate border-spacing-0">
              <caption className="sr-only">정산 내역, 최신순</caption>
              <thead className="sticky top-0 z-10 bg-surface">
                <tr className="text-left text-xs font-medium text-ink-sub">
                  <th scope="col" className={`${HEAD} pr-3`}>
                    날짜
                  </th>
                  <th scope="col" className={`${HEAD} pr-3`}>
                    이름
                  </th>
                  <th scope="col" className={`${HEAD} pr-3`}>
                    사유
                  </th>
                  <th scope="col" className={`${HEAD} text-right`}>
                    금액
                  </th>
                </tr>
              </thead>
              <tbody>
                {ledger.map((entry) => (
                  <LedgerRow key={entry.fineId} entry={entry} />
                ))}
              </tbody>
            </table>
          </div>
        </div>
      )}
    </section>
  )
}

const HEAD = 'border-b border-line pb-2 font-medium'
const CELL = 'h-9 border-b border-line py-1'

function LedgerRow({ entry }: { entry: LedgerEntry }) {
  return (
    <tr>
      <td className={`${CELL} pr-3 text-xs font-medium whitespace-nowrap text-ink-sub`}>
        {formatMonthDay(entry.date)}
        {/* 좁은 목록(폰)에서는 이름에 자리를 주려고 요일을 뺀다. */}
        <span className="hidden @min-[400px]/ledger:inline"> ({formatWeekday(entry.date)})</span>
      </td>
      <td className={`${CELL} pr-3`}>
        <span className="block min-w-14 text-sm font-medium [overflow-wrap:anywhere] text-ink @min-[400px]/ledger:whitespace-nowrap">{entry.displayName}</span>
      </td>
      <td className={`${CELL} pr-3`}>
        {/* 좁은 화면에서는 배지가 줄을 바꾼다(배지가 잘리지 않게). */}
        <span className="flex flex-wrap items-center gap-1">
          <DayStatusBadge status={entry.reason} />
          {entry.cancelled && <CancelledBadge />}
        </span>
      </td>
      <td
        className={`${CELL} text-right text-sm font-bold whitespace-nowrap ${
          entry.cancelled ? 'text-ink-sub line-through' : 'text-ink'
        }`}
      >
        {formatWon(entry.amount)}원{entry.cancelled && <span className="sr-only"> (취소됨)</span>}
      </td>
    </tr>
  )
}
