// 오늘 인증 화면의 "반려된 인증" (지난 날짜의 반려, Today.myRejections 가운데 오늘이 아닌 것). Figma 34:5590.
// 카드 공통(CARD) 안에 제목 + 안내(Alert Warning: 다시 올릴 수 없고 벌금이 붙었다는 것) + 날짜별 줄.
// 줄 모양은 v3/ExemptionRow(30:534)의 바탕(bg/page, 둥글기 16px, 안쪽 16px)을 따른다.
// 줄: "11월 28일 (토) 인증" + "반려" 배지, 그 아래 "11월 29일 (일) 오후 9:14에 반려됨". 서버 순서(최신순) 그대로.
import type { Rejection } from '../api/types'
import { formatKoreanDateTime, formatKoreanDate } from '../lib/format'
import { Alert } from './Alert'
import { DayStatusBadge } from './Badge'
import { CARD } from './cardStyle'

export function RejectionList({ rejections }: { rejections: Rejection[] }) {
  return (
    <section aria-labelledby="rejection-list-title" className={CARD}>
      <h2 id="rejection-list-title" className="text-card-title font-medium text-ink">
        반려된 인증
      </h2>
      <Alert tone="warning">
        방장이 지난 날짜의 인증을 반려했어요. 지난 날짜는 다시 올릴 수 없어서 그날 벌금이 붙었어요. 면제가 승인된 날은
        벌금이 붙지 않아요.
      </Alert>
      <ul className="flex flex-col gap-3">
        {rejections.map((rejection) => {
          const rejectedAt = formatKoreanDateTime(rejection.rejectedAt)
          return (
            <li key={rejection.certificationId} className="flex flex-col gap-1 rounded-2xl bg-page p-4">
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
