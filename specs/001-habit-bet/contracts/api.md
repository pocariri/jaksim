# API Contract: 작심내기

**Date**: 2026-11-26 | **Data model**: [../data-model.md](../data-model.md)

프론트엔드와 백엔드가 주고받는 약속이다. 구현 뒤에는 Swagger 화면이 자동 생성 문서가 되며,
이 문서와 다르면 이 문서를 먼저 고친다.

Swagger 화면은 `/api/swagger-ui`, 그 화면이 읽는 문서는 `/api/v3/api-docs`에 둔다. 둘 다 `/api` 아래라서
Nginx의 `/api` 프록시를 그대로 타며, 로그인 없이 열 수 있다.

## 공통

- 모든 주소는 `/api`로 시작한다. 요청과 응답 본문은 JSON(사진 올리기만 `multipart/form-data`).
- 로그인은 세션 쿠키로 유지한다. 프론트엔드는 같은 주소에서 요청하므로 따로 붙일 것이 없다.
- 날짜는 `YYYY-MM-DD`, 시각은 ISO 8601(`+09:00`), 금액은 원 단위 정수.
- 모든 id(`id`, `membershipId`, `certificationId`, `fineId` 등)는 숫자다.
- 이름 뒤에 `?`가 붙은 필드는 값이 없을 때 필드를 빼지 않고 `null`로 내려 준다. `fineCap`도 상한이 없으면 `null`이다.
- 역할을 뜻하는 필드(`myRole`, `Member.role`, `Board.rows[].role`)의 값은 모두 `OWNER` / `MEMBER`다.
- `Certification.status`의 값은 `APPROVED` / `REJECTED`다.
- `inviteCode`는 방장뿐 아니라 모든 구성원에게 내려 준다(FR-007).
- 오류 응답: `{ "code": "INVITE_CODE_NOT_FOUND", "message": "초대 코드가 올바르지 않아요." }`
  `message`는 화면에 그대로 보여 줄 수 있는 한국어 문장이다.

| HTTP 상태 | 뜻 |
|---|---|
| 400 | 입력값이 규칙에 맞지 않음 |
| 401 | 로그인하지 않음 |
| 403 | 구성원이 아니거나 방장 권한이 없음 |
| 404 | 대상이 없음 |
| 409 | 지금 상태에서는 할 수 없음 (이미 인증함, 기간 아님, 정원 초과 등) |
| 413 | 파일이 10MB를 넘음 |

## 계정

| 메서드와 주소 | 요청 | 응답 | 비고 |
|---|---|---|---|
| POST `/api/auth/signup` | `{loginId, password, displayName}` | 201 `Me` | 가입하면 바로 로그인 상태. 아이디 중복은 409 `LOGIN_ID_TAKEN` |
| POST `/api/auth/login` | `{loginId, password}` | 200 `Me` | 틀리면 401 `BAD_CREDENTIALS` |
| POST `/api/auth/logout` | 없음 | 204 | |
| GET `/api/auth/me` | 없음 | 200 `Me` | 로그인 안 했으면 401 |

`Me` = `{ id, loginId, displayName }`

## 그룹

| 메서드와 주소 | 요청 | 응답 | 비고 |
|---|---|---|---|
| GET `/api/groups` | 없음 | 200 `GroupSummary[]` | 내가 속한 그룹 |
| POST `/api/groups` | `{goal, startDate, endDate, dailyFine, fineCap?}` | 201 `GroupDetail` | 만든 사람이 방장 |
| POST `/api/groups/join` | `{inviteCode}` | 200 `GroupDetail` | 초대 코드는 서버가 앞뒤 공백을 없애고 대문자로 바꾼 뒤 찾는다. 이미 구성원이면 그대로 200. 없는 코드 404 `INVITE_CODE_NOT_FOUND`, 종료일이 지난 그룹 409 `GROUP_ENDED`, 20명이 찬 그룹 409 `GROUP_FULL` |
| GET `/api/groups/{groupId}` | 없음 | 200 `GroupDetail` | 구성원만 |

- `GroupSummary` = `{ id, goal, startDate, endDate, phase, myRole, memberCount }`
- `GroupDetail` = `GroupSummary` + `{ dailyFine, fineCap, inviteCode, members: Member[] }`
- `Member` = `{ membershipId, displayName, role, joinedDate }`
- `phase` = `UPCOMING`(시작 전) / `ACTIVE`(기간 중) / `GRACE`(종료 다음 날, 반려·면제 처리만 가능) / `CLOSED`
- `myRole` = `OWNER` / `MEMBER`
- 내 그룹 목록은 최근에 참여한 순, `members`는 참여한 순으로 내려 준다.
- 없는 그룹은 404 `NOT_FOUND`, 구성원이나 방장이 아니면 403 `FORBIDDEN`이다(이후 모든 그룹 API 공통).
- 비밀번호는 8~64자다(저장 방식인 BCrypt가 72바이트까지만 받는다).
- `POST /api/auth/logout`은 로그인한 상태에서만 부를 수 있다(아니면 401).

## 폰 화면

| 메서드와 주소 | 요청 | 응답 | 비고 |
|---|---|---|---|
| GET `/api/groups/{groupId}/today` | 없음 | 200 `Today` | |
| POST `/api/groups/{groupId}/certifications` | multipart `photo` | 201 `Certification` | 기간 아님 409 `OUT_OF_PERIOD`, 이미 인증함 409 `ALREADY_CERTIFIED`, 형식 오류·빈 파일 400 `INVALID_INPUT`, 크기 초과 413 `FILE_TOO_LARGE` |
| GET `/api/certifications/{certId}/photo` | 없음 | 200 이미지 | 같은 그룹 구성원만. 반려된 사진은 올린 본인과 방장만. 아니면 403 |
| POST `/api/certifications/{certId}/reject` | 없음 | 200 `Certification` | 방장만(아니면 403). 본인 인증 409 `CANNOT_REJECT_OWN`, 기간 밖 409 `OUT_OF_PERIOD`, 이미 반려됨 409 `ALREADY_REJECTED` |

- `Today` = `{ date, goal, phase, canUpload, myTotalFine, my: TodayEntry, members: TodayEntry[], myRejections: Rejection[] }`
- `myTotalFine`은 내 누적 벌금(원)이다. 현황판의 내 벌금과 같은 값이고, 정산이 생기기 전에는 0이다.
- `TodayEntry` = `{ membershipId, displayName, status, certification? }` (`status`는 아래 `DayStatus`)
- `Certification` = `{ id, membershipId, date, status, uploadedAt, photoUrl, canReject }`
- `Rejection` = `{ certificationId, date, rejectedAt }` (내 인증 가운데 반려된 것, 최신순)
- `TodayEntry.certification`에는 인정된 인증만 담는다. 반려된 인증은 본인에게 `myRejections`로만 알린다.
- `members`는 나를 포함한 모든 구성원이고 참여한 순이다.
- `canUpload`는 기간 중(`ACTIVE`)이고 오늘 인정된 인증이 없을 때만 true다.
- 종료일이 지난 뒤(`GRACE`, `CLOSED`)에는 `today`의 `status`를 `NOT_APPLICABLE`로 내려 준다.
- `photoUrl`은 같은 주소의 상대 경로(`/api/certifications/{id}/photo`)라서 `<img src>`에 그대로 넣는다.
- `canReject`는 방장이 다른 구성원의 인정된 인증을 볼 때, 오늘이 그룹 시작일부터 종료 다음 날까지이면 true다. 그 밖에는 false다.
- `myRejections`는 반려된 시각이 최신인 순이다. 오늘 날짜의 반려가 있고 `canUpload`가 true면 다시 올릴 수 있다.
- 반려된 날의 `TodayEntry.status`는 `REJECTED`이고 `certification`은 `null`이다. 다시 올려 인정되면 `CERTIFIED`로 돌아온다.
- 사진 형식은 파일 이름이나 Content-Type이 아니라 파일 앞부분 바이트로 판별한다.

## PC 현황판

| 메서드와 주소 | 요청 | 응답 |
|---|---|---|
| GET `/api/groups/{groupId}/board` | 없음 | 200 `Board` |

```text
Board = {
  group:   GroupDetail,
  today:   "2026-11-26",
  dates:   ["2026-11-13", ...],              // 시작일 ~ 종료일
  rows:    [{ membershipId, displayName, role,
              days: [{ date, status, certificationId?, uploadedAt?, canReject }] }],
  ranking: [{ rank, membershipId, displayName, certifiedDays, totalFine }],
  fines:   [{ membershipId, displayName, totalFine, rawFine, capReached }],
  fund:    12000,                            // 사람별 totalFine의 합
  ledger:  [{ fineId, date, membershipId, displayName, amount, reason, cancelled }]  // 최신순
}
```

- `DayStatus` = `CERTIFIED`(인증) / `MISSED`(미인증) / `REJECTED`(반려) / `EXEMPT`(면제) / `NOT_APPLICABLE`(대상 아님) / `FUTURE`(아직 오지 않은 날)
- `reason` = `MISSED` / `REJECTED`
- `rawFine`은 상한을 적용하기 전의 합, `totalFine`은 적용한 뒤의 값이다.
- `days[].certificationId`는 `CERTIFIED` 칸에만 담는다. 방장에게는 `REJECTED` 칸에도 담아 반려한 사진을 다시 볼 수 있게 한다.
- `days[].canReject`는 지금 보는 사람이 그 칸의 인증을 반려할 수 있으면 true다(`Certification.canReject`와 같은 규칙). 현황판의 사진 창은 이 값이 참일 때만 반려 버튼을 보여 준다.
- `days[].uploadedAt`은 `certificationId`가 가리키는 인증을 올린 시각이다. `certificationId`가 없으면 `null`이다. 현황판의 사진 창이 올린 시각을 보여 주는 데 쓴다.
- `certificationId`가 없는 칸은 `null`로 내려 준다. 화면은 `/api/certifications/{certificationId}/photo`로 사진을 보여 준다.
- `rows`와 `fines`는 참여한 순이다. `ledger`는 날짜가 최신인 순이고, 같은 날짜는 나중에 만든 기록이 먼저다.
- `rank`는 1부터 차례로 붙이고 같은 순위를 공유하지 않는다(인증한 날 수 → 누적 벌금이 적은 순 → 먼저 참여한 순).

## 사정 면제

| 메서드와 주소 | 요청 | 응답 | 비고 |
|---|---|---|---|
| GET `/api/groups/{groupId}/exemptions` | 없음 | 200 `Exemption[]` | 방장은 그룹 전체, 구성원은 자기 것만 |
| POST `/api/groups/{groupId}/exemptions` | `{date, reason}` | 201 `Exemption` | 지난 날짜 400, 중복·인증한 날·기간 밖 409. 방장 본인은 바로 `APPROVED` |
| POST `/api/exemptions/{exemptionId}/approve` | 없음 | 200 `Exemption` | 방장만. 처리 기간 밖 409 |
| POST `/api/exemptions/{exemptionId}/reject` | 없음 | 200 `Exemption` | 방장만 |

`Exemption` = `{ id, membershipId, displayName, date, reason, status, createdAt, decidedAt? }`
`status` = `PENDING` / `APPROVED` / `REJECTED` (처리 기간이 지난 `PENDING`은 `REJECTED`로 내려 준다)

- 목록은 최근에 낸 순이다. 방장에게는 대기·승인·거절을 모두 준다. 대기 목록은 화면이 `PENDING`만 골라 보여 준다.
- 신청은 오늘이 그룹 시작일~종료일일 때만, 오늘부터 종료일까지의 날짜로 할 수 있다. 사유는 앞뒤 공백을 빼고 1~100자다.
- 신청 오류: 지난 날짜 400 `INVALID_INPUT`, 기간 밖 409 `OUT_OF_PERIOD`, 중복 409 `ALREADY_REQUESTED`, 인증한 날 409 `ALREADY_CERTIFIED`. 반려만 된 날과 거절된 날은 다시 신청할 수 있다.
- 승인·거절 오류: 방장이 아니면 403, 처리 기간(종료 다음 날까지) 밖 409 `OUT_OF_PERIOD`, 이미 처리됨 409 `ALREADY_DECIDED`.
- 승인하면 그날 이미 붙은 벌금을 취소한다. 정산 내역에는 `cancelled: true`로 남는다.
- 면제된 날에도 사진을 올릴 수 있다(`canUpload` true, `status` `EXEMPT`). 올리면 `CERTIFIED`가 되고, 그 인증이 반려되면 벌금 없이 `EXEMPT`로 돌아온다.
- 앞날의 승인된 면제는 현황판에서 `EXEMPT`, 대기·거절은 `FUTURE`로 보인다.

API에서는 인증과 면제 모두 `reject` / `REJECTED`를 쓰지만, 화면 문구는 명세를 따라 인증은 "반려", 면제는 "거절"로 구분한다.

## 실시간 알림 (SSE)

| 메서드와 주소 | 응답 |
|---|---|
| GET `/api/groups/{groupId}/events` | `text/event-stream`. 구성원만 |

- 그룹에 변화(참여, 인증, 반려, 면제 신청·승인·거절, 벌금 기록·취소)가 생기면 `event: changed`를 보낸다. 본문은 비어 있다.
  알림은 변경이 DB에 커밋된 뒤에 보낸다. 커밋 전에 보내면 화면이 옛 데이터를 불러온다.
- 정산은 새 벌금이 0건이어도 처리한 그룹마다 `changed`를 보낸다. 날짜가 바뀌었으므로 열려 있는 화면이
  어제의 "인증 완료"에 머물지 않게 하기 위해서다.
- 연결 직후 `retry: 2000`을 보내고, 30초마다 주석 줄(`: ping`)을 보내 연결을 유지한다.
- `changed`는 `event: changed` 다음에 빈 `data:` 줄을 붙여 보낸다. 브라우저의 EventSource는 data 줄이 없는 이벤트를 버린다.
- 서버는 연결을 30분 뒤에 닫는다. 화면이 다시 연결하고 조회를 다시 불러온다.
- 정산은 정산할 날짜가 없던 그룹에도 `changed`를 보낸다. 시연 데이터를 다시 만들면 지워진 그룹에도 보낸다(그 화면은 다시 불러올 때 404를 받는다).
- 이미 구성원인 사람이 다시 참여하거나, 요청이 실패해 저장되지 않은 경우에는 보내지 않는다.
- 연결 요청의 401·403·404는 다른 그룹 API와 같은 JSON 오류다.
- 화면은 `changed`를 받거나 연결이 다시 열리면 `today`, `board`, `exemptions`를 다시 불러온다.
- 화면은 브라우저의 자동 재연결에만 기대지 않는다. 오류가 나서 연결이 닫힌 상태가 되면 2초 뒤 직접 다시 열고,
  `GET /api/auth/me`가 401이면 로그인 화면으로 보낸다. (브라우저는 200이 아닌 응답을 받으면 재연결을 멈추는 것으로 알고 있다.)

## 운영자 (화면 없음)

요청 헤더 `X-Admin-Key`가 서버 환경 변수 `ADMIN_KEY`와 같아야 한다. 다르면 403.

**바깥에서는 부를 수 없다.** Nginx는 `/api/admin`을 404로 막고, 백엔드의 8080 포트는 서버 자신(`127.0.0.1`)에만 연다.
운영자 명령은 서버(또는 개발 컴퓨터) 안에서 `http://localhost:8080`으로 직접 부른다. HTTP로 서비스하므로 키가 인터넷을 지나가지 않게 하기 위해서다.

| 메서드와 주소 | 요청 | 응답 | 비고 |
|---|---|---|---|
| POST `/api/admin/settle?date=YYYY-MM-DD` | 없음 | 200 `{ settledThrough, groups, finesCreated, finesCancelled }` | 모든 그룹을 지정한 날짜까지 정산. 여러 번 불러도 결과가 같다. `date`가 오늘 이후면 400 `SETTLE_DATE_NOT_PAST` |
| POST `/api/admin/demo-seed?unsettledDays=N` | 없음 | 200 `{ groupId, inviteCode, accounts: [{loginId, displayName, role}] }` | 시연용 그룹과 계정을 지우고 다시 만든다. `unsettledDays`는 0~5, 기본 0 |

시연용 계정의 비밀번호는 환경 변수 `DEMO_PASSWORD`로 넣고 응답에 담지 않는다.

### 시연 데이터의 내용 (demo-seed)

- **기간**: 실행하는 날을 기준으로 `오늘-14` ~ `오늘+7`. 언제 실행해도 오늘이 기간 안에 든다.
- **사람**: 가상 구성원 4명과 시연자 1명. **방장은 가상 구성원 한 명**이고 시연자는 일반 구성원이다.
  방장은 자기 인증을 반려할 수 없으므로, 시연에서 "시연자가 올리고 방장이 반려"하려면 계정이 달라야 한다.
- **벌금 설정**: 하루 벌금 1,000원, 상한 5,000원. 상한에 닿은 사람이 한 명 나오게 기록을 넣는다.
- **꼭 들어가는 경우**: 기간 중간에 참여한 사람 1명, 반려된 인증 1건, 승인된 면제 1건, 상한 도달 1명.
- **사진**: 백엔드에 넣어 둔 견본 그림 몇 장을 사진 저장 폴더로 복사해 쓴다.
- **벌금**: 인증·반려·면제 기록만 직접 넣고, 벌금은 정산 함수를 불러서 만든다. 벌금을 직접 넣지 않는다(계산 규칙을 한 곳에 두기 위해).
- **`unsettledDays`**: 기본 0이면 어제까지 정산한 상태로 만든다(발표용). N을 주면 최근 N일을 정산하지 않은 채로 만들어,
  바로 이어서 `settle`을 날짜별로 실행하며 벌금이 붙는 과정을 볼 수 있다(검증용). 이 상태는 다음 자동 정산이나 서버 재시작 때 따라잡힌다.
- 시연자의 오늘 인증은 넣지 않는다. 시연에서 직접 올린다.
