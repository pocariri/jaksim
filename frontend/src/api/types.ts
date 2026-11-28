// contracts/api.md(specs/001-habit-bet/contracts/api.md)의 요청·응답 형식을 옮긴 타입.
// 문서가 바뀌면 이 파일도 같이 고친다.
//
// 공통 약속
// - 날짜는 'YYYY-MM-DD', 시각은 ISO 8601('+09:00') 문자열, 금액은 원 단위 정수.
// - 문서에 형식이 적혀 있지 않은 id 값은 숫자로 둔다.
// - 문서에 '?'로 적힌 필드는 빠질 수도, null로 올 수도 있다고 보고 둘 다 받는다.

/** 'YYYY-MM-DD' */
export type DateString = string
/** ISO 8601 시각(예: '2026-11-26T09:12:00+09:00') */
export type DateTimeString = string

// ---------- 공통 ----------

/** 2xx가 아닐 때의 본문. message는 화면에 그대로 보여 줄 수 있는 한국어 문장이다. */
export interface ErrorResponse {
  code: string
  message: string
}

// ---------- 값 목록 ----------

/** UPCOMING(시작 전) / ACTIVE(기간 중) / GRACE(종료 다음 날, 반려·면제 처리만 가능) / CLOSED */
export const GROUP_PHASES = ['UPCOMING', 'ACTIVE', 'GRACE', 'CLOSED'] as const
export type GroupPhase = (typeof GROUP_PHASES)[number]

/** 방장 / 일반 구성원. myRole과 Member.role, Board 행의 role에 쓴다. */
export const ROLES = ['OWNER', 'MEMBER'] as const
export type Role = (typeof ROLES)[number]

/** CERTIFIED(인증) / MISSED(미인증) / REJECTED(반려) / EXEMPT(면제) / NOT_APPLICABLE(대상 아님) / FUTURE(아직 오지 않은 날) */
export const DAY_STATUSES = [
  'CERTIFIED',
  'MISSED',
  'REJECTED',
  'EXEMPT',
  'NOT_APPLICABLE',
  'FUTURE',
] as const
export type DayStatus = (typeof DAY_STATUSES)[number]

/** 벌금 기록(ledger)의 사유 */
export const FINE_REASONS = ['MISSED', 'REJECTED'] as const
export type FineReason = (typeof FINE_REASONS)[number]

/** 면제 신청 상태. 처리 기간이 지난 PENDING은 서버가 REJECTED로 내려 준다. */
export const EXEMPTION_STATUSES = ['PENDING', 'APPROVED', 'REJECTED'] as const
export type ExemptionStatus = (typeof EXEMPTION_STATUSES)[number]

// ---------- 계정 ----------

export interface Me {
  id: number
  loginId: string
  displayName: string
}

export interface SignupRequest {
  loginId: string
  password: string
  displayName: string
}

export interface LoginRequest {
  loginId: string
  password: string
}

// ---------- 그룹 ----------

export interface GroupSummary {
  id: number
  goal: string
  startDate: DateString
  endDate: DateString
  phase: GroupPhase
  myRole: Role
  memberCount: number
}

export interface Member {
  membershipId: number
  displayName: string
  role: Role
  joinedDate: DateString
}

export interface GroupDetail extends GroupSummary {
  dailyFine: number
  /** 벌금 상한. 만들 때 생략할 수 있으므로 상한이 없으면 null로 본다. */
  fineCap: number | null
  inviteCode: string
  members: Member[]
}

export interface CreateGroupRequest {
  goal: string
  startDate: DateString
  endDate: DateString
  dailyFine: number
  fineCap?: number
}

export interface JoinGroupRequest {
  inviteCode: string
}

// ---------- 폰 화면 ----------

/** 인증 상태: 인정됨 / 반려됨 */
export const CERTIFICATION_STATUSES = ['APPROVED', 'REJECTED'] as const
export type CertificationStatus = (typeof CERTIFICATION_STATUSES)[number]

export interface Certification {
  id: number
  membershipId: number
  date: DateString
  status: CertificationStatus
  uploadedAt: DateTimeString
  /** 사진을 내려 주는 주소. 화면은 이 값을 그대로 img의 src로 쓴다. */
  photoUrl: string
  /** 지금 보는 사람이 이 인증을 반려할 수 있으면 true(방장, 남의 인증, 반려 가능 기간). 화면은 true일 때만 반려 버튼을 보여 준다. */
  canReject: boolean
}

/** 내 인증 가운데 반려된 것(최신순) */
export interface Rejection {
  certificationId: number
  date: DateString
  rejectedAt: DateTimeString
}

export interface TodayEntry {
  membershipId: number
  displayName: string
  status: DayStatus
  /** 인정된 인증만 담긴다. */
  certification?: Certification | null
}

export interface Today {
  date: DateString
  goal: string
  phase: GroupPhase
  canUpload: boolean
  /** 내 누적 벌금(원). 현황판의 내 벌금과 같은 값이고, 정산이 생기기 전에는 0이다. */
  myTotalFine: number
  my: TodayEntry
  /** 화면은 my와 같은 membershipId가 들어 있어도 빼고 친구 목록으로 쓴다. */
  members: TodayEntry[]
  /** 내 인증 가운데 반려된 것(최신순). date가 오늘이면 다시 올릴 수 있는 반려, 그 밖은 지난 반려다. */
  myRejections: Rejection[]
}

// ---------- PC 현황판 ----------

export interface BoardDay {
  date: DateString
  status: DayStatus
  /** CERTIFIED 칸에만 담긴다. 방장에게는 REJECTED 칸에도 담긴다. */
  certificationId?: number | null
  /** certificationId가 가리키는 인증을 올린 시각. certificationId가 없으면 null. 아직 안 내려 주는 서버도 있어 빠질 수 있다. */
  uploadedAt?: DateTimeString | null
  /**
   * 지금 보는 사람이 이 칸의 인증을 반려할 수 있으면 true(Certification.canReject와 같은 규칙).
   * 화면은 true일 때만 반려 버튼을 보여 준다. 값이 빠져 와도 false로 본다.
   */
  canReject?: boolean
}

export interface BoardRow {
  membershipId: number
  displayName: string
  role: Role
  days: BoardDay[]
}

export interface RankingEntry {
  rank: number
  membershipId: number
  displayName: string
  certifiedDays: number
  totalFine: number
}

export interface FineSummary {
  membershipId: number
  displayName: string
  /** 상한을 적용한 뒤의 값 */
  totalFine: number
  /** 상한을 적용하기 전의 합 */
  rawFine: number
  capReached: boolean
}

export interface LedgerEntry {
  fineId: number
  date: DateString
  membershipId: number
  displayName: string
  amount: number
  reason: FineReason
  cancelled: boolean
}

export interface Board {
  group: GroupDetail
  today: DateString
  /** 시작일 ~ 종료일 */
  dates: DateString[]
  rows: BoardRow[]
  ranking: RankingEntry[]
  fines: FineSummary[]
  /** 사람별 totalFine의 합 */
  fund: number
  /** 최신순 */
  ledger: LedgerEntry[]
}

// ---------- 사정 면제 ----------

export interface Exemption {
  id: number
  membershipId: number
  displayName: string
  date: DateString
  /** 신청자가 적은 사유(자유 입력 글) */
  reason: string
  status: ExemptionStatus
  createdAt: DateTimeString
  decidedAt?: DateTimeString | null
}

export interface CreateExemptionRequest {
  date: DateString
  reason: string
}
