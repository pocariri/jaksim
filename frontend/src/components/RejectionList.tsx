// 폰 화면의 "반려된 인증" (지난 날짜의 반려, Today.myRejections 가운데 오늘이 아닌 것).
// Figma에 없는 부분이라 기존 카드 틀(CARD), Alert(Warning), Badge(반려)로 단순하게 만들었다.
// 줄 모양은 ExemptionRow(7:400)의 바탕(bg/subtle, 둥글기 16px, 안쪽 16px)을 따랐다.
// - 제목 + 안내(다시 올릴 수 없고 벌금이 붙었다는 것) + 날짜별 줄(인증한 날짜, "반려" 배지, 반려한 시각). 서버 순서(최신순) 그대로.
import type { Rejection } from '../api/types'
import { formatDateTime, formatKoreanDate } from '../lib/format'
import { Alert } from './Alert'
import { DayStatusBadge } from './Badge'
import { CARD } from './cardStyle'

export function RejectionList({ rejections }: { rejections: Rejection[] }) {
  return (
    <section aria-labelledby="rejection-list-title" className={CARD}>
      <h2 id="rejection-list-title" className="text-lg font-bold text-ink">
        반려된 인증
      </h2>
      <Alert tone="warning">
        방장이 지난 날짜의 인증을 반려했어요. 지난 날짜는 다시 올릴 수 없어서 그날 벌금이 붙었어요. 면제가 승인된 날은
        벌금이 붙지 않아요.
      </Alert>
      <ul className="flex flex-col gap-3">
        {rejections.map((rejection) => {
          const rejectedAt = formatDateTime(rejection.rejectedAt)
          return (
            <li key={rejection.certificationId} className="flex flex-col gap-1 rounded-2xl bg-subtle p-4">
              <div className="flex items-center gap-2">
                <p className="min-w-0 flex-1 text-sm font-bold text-ink">{formatKoreanDate(rejection.date)} 인증</p>
                <DayStatusBadge status="REJECTED" />
              </div>
              {rejectedAt && <p className="text-sm text-ink-sub">{rejectedAt}에 반려됨</p>}
            </li>
          )
        })}
      </ul>
    </section>
  )
}
