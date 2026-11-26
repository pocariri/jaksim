# Data Model: 작심내기

**Date**: 2026-11-26 | **Spec**: [spec.md](./spec.md) | **Research**: [research.md](./research.md)

금액은 모두 원 단위 정수, 날짜는 한국 시간 기준의 날짜(`LocalDate`)다.

## 테이블

### users (사용자)

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| login_id | 문자 4~20 | 유일. 영문 소문자·숫자 |
| password_hash | 문자 | BCrypt 결과. 원래 비밀번호는 8자 이상 |
| display_name | 문자 1~12 | 화면에 보이는 이름 |
| created_at | 시각 | |

### bet_group (그룹)

`group`은 SQL 예약어라 `bet_group`으로 쓴다.

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| goal | 문자 1~50 | 목표 |
| start_date | 날짜 | 만들 때 오늘이거나 그 뒤 (시연 데이터는 예외) |
| end_date | 날짜 | start_date와 같거나 그 뒤 |
| daily_fine | 정수 | 1 이상 |
| fine_cap | 정수, 비어 있을 수 있음 | 있으면 daily_fine 이상 |
| invite_code | 문자 8 | 유일. 영문 대문자와 숫자의 무작위 조합 |
| owner_id | users 참조 | 방장 |
| last_settled_date | 날짜, 비어 있을 수 있음 | 벌금 정산을 마친 마지막 날짜 |
| created_at | 시각 | |

만든 뒤에는 goal, 기간, 벌금, 상한을 바꾸지 않는다.

### membership (구성원 자격)

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| group_id | bet_group 참조 | |
| user_id | users 참조 | (group_id, user_id) 유일 |
| role | OWNER / MEMBER | 그룹마다 OWNER는 한 명 |
| joined_at | 시각 | 순위 동점 처리에 쓴다 |
| joined_date | 날짜 | 참여한 날(한국 시간) |

- 그룹당 최대 20명. 종료일이 지난 그룹에는 참여할 수 없다.
- **벌금 대상 시작일** = `max(group.start_date, joined_date)`.

### certification (인증)

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| membership_id | membership 참조 | |
| cert_date | 날짜 | 서버가 사진을 모두 받은 시각의 날짜 |
| photo_path | 문자 | 서버 디스크의 무작위 파일 이름 |
| content_type | 문자 | image/jpeg, image/png, image/webp |
| status | APPROVED / REJECTED | 올리면 APPROVED |
| uploaded_at | 시각 | |
| rejected_at | 시각, 비어 있을 수 있음 | |

- 한 (membership_id, cert_date)에 APPROVED는 하나뿐이다. REJECTED는 여러 개일 수 있다.
  아래 "잠금 규칙"에 따라 그룹 행을 잠근 뒤 APPROVED가 있는지 확인해 지킨다.
- 상태 전이: `APPROVED → REJECTED` 한 방향뿐이다. 되돌리기는 없다.

### fine (벌금 기록)

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| membership_id | membership 참조 | |
| fine_date | 날짜 | (membership_id, fine_date) 유일 |
| amount | 정수 | 항상 그룹의 daily_fine |
| reason | MISSED / REJECTED | 미인증 / 반려 |
| cancelled | 참·거짓 | 면제 승인으로 취소되면 참 |
| cancelled_at | 시각, 비어 있을 수 있음 | |
| created_at | 시각 | |

- 상태 전이: `유효 → 취소` 한 방향뿐이다. 취소된 기록은 지우지 않고 정산 내역에 "취소(면제)"로 보여 준다.

### exemption (면제 신청)

| 필드 | 형식 | 규칙 |
|---|---|---|
| id | 숫자, 자동 증가 | 기본 키 |
| membership_id | membership 참조 | |
| exempt_date | 날짜 | 신청 시점의 오늘 이상, 그룹 종료일 이하 |
| reason | 문자 1~100 | 사유 |
| status | PENDING / APPROVED / REJECTED | 방장 본인의 신청은 바로 APPROVED |
| created_at | 시각 | |
| decided_at | 시각, 비어 있을 수 있음 | |

- 한 (membership_id, exempt_date)에 PENDING 또는 APPROVED는 하나뿐이다. REJECTED 뒤에는 다시 신청할 수 있다.
- 그날 APPROVED 인증이 있으면 신청할 수 없다.
- 상태 전이: `PENDING → APPROVED` 또는 `PENDING → REJECTED`. 그룹 종료 다음 날이 지나도록 PENDING이면
  조회할 때 거절로 취급하고 더는 승인할 수 없다(따로 바꿔 쓰는 작업은 두지 않는다).

## 관계

```text
users 1 ── N membership N ── 1 bet_group
                │
                ├── N certification
                ├── N fine
                └── N exemption
```

## 계산 규칙 (저장하지 않고 조회할 때 계산)

### 날짜 한 칸의 상태 (구성원 × 날짜, 위에서부터 먼저 맞는 것)

| 순서 | 조건 | 상태 |
|---|---|---|
| 1 | 날짜 < 벌금 대상 시작일 | 대상 아님 |
| 2 | 날짜 > 오늘 이고 승인된 면제 있음 | 면제 |
| 3 | 날짜 > 오늘 | 아직 오지 않은 날 |
| 4 | APPROVED 인증 있음 | 인증 |
| 5 | APPROVED 면제 있음 | 면제 |
| 6 | REJECTED 인증 있음 | 반려 |
| 7 | 그 밖 | 미인증 (오늘이면 아직 벌금 없음) |

### 벌금 맞추기 (reconcile)

한 구성원의 한 날짜에 대해:

- **벌금이 있어야 하는 조건**: 날짜가 벌금 대상 시작일 이상이고, `last_settled_date` 이하이며(정산이 끝난 날),
  APPROVED 인증이 없고, APPROVED 면제가 없다.
- `last_settled_date`가 비어 있으면 정산이 끝난 날이 없는 것으로 본다(조건은 항상 거짓).
  예: 첫날의 인증을 첫 정산 전에 반려하면 그때는 벌금이 생기지 않고, 정산 때 사유 `REJECTED` 한 건만 생긴다.
- 조건이 참인데 벌금 기록이 없으면 만든다. 사유는 그날 REJECTED 인증이 있으면 `REJECTED`, 없으면 `MISSED`.
- 조건이 거짓인데 취소되지 않은 벌금 기록이 있으면 취소한다.
- 그 밖에는 아무것도 하지 않는다.

부르는 곳: ① 정산(그룹의 모든 구성원 × 정산할 날짜, 끝나면 `last_settled_date` 갱신), ② 인증 반려, ③ 면제 승인.
인증 올리기에서는 부르지 않는다. 오늘 날짜에만 올릴 수 있고 오늘은 정산되지 않으므로 맞출 벌금이 없다.

### 정산 대상 날짜

그룹마다 `max(start_date, last_settled_date + 1)`부터 `min(어제, end_date)`까지.
`last_settled_date`가 비어 있으면 `start_date`부터다. 범위가 비어 있으면 할 일이 없다.

- **정산할 그룹은 phase로 거르지 않는다.** `last_settled_date`가 비어 있거나 `min(어제, end_date)`보다 앞선 그룹이 대상이다.
  종료일의 벌금은 종료 다음 날 00:00 정산에서 붙으므로, 기간 중인 그룹만 고르면 마지막 날 벌금이 빠진다.
- **오늘과 앞으로의 날짜는 절대 정산하지 않는다.** 자동 정산과 운영자 정산 모두 어제까지만 처리한다.
  오늘을 미리 정산하면 그 뒤에 올린 인증에 벌금이 남는다.
- 정산은 그룹 하나당 트랜잭션 하나로 한다. 한 그룹의 실패가 다른 그룹을 막지 않는다.
- 실행 시점: 매일 00:00(한국 시간), 서버가 켜질 때 한 번, 운영자가 직접 실행할 때.

### 잠금 규칙 (겹쳐 실행돼도 틀어지지 않게)

그룹의 상태를 바꾸는 작업은 모두 트랜잭션을 시작하자마자 그 그룹의 `bet_group` 행을 잠근다(`SELECT ... FOR UPDATE`).

- 대상: 그룹 참여, 인증 올리기, 반려, 면제 신청·승인·거절, 그룹별 정산.
- 순서: ① 그룹 행 잠금 → ② 시계를 읽어 오늘 날짜를 정함 → ③ 검사와 변경 → ④ 커밋 → ⑤ 커밋이 끝난 뒤 `changed` 알림.
- 사진 파일은 잠그기 전에 디스크에 먼저 저장하고, 트랜잭션이 실패하면 파일을 지운다.
- 이 규칙으로 막는 것: 같은 날 중복 인증, 정원 초과 참여, 면제 중복 신청, 정산과 반려·면제 승인·자정 직전 업로드가 겹쳐
  벌금이 빠지거나 잘못 남는 경우, 정산이 동시에 두 번 도는 경우.
- 그룹당 20명 이하라 그룹 단위 잠금의 성능 부담은 없다.

### 누적 벌금, 공동 기금, 순위

- 사람별 누적 벌금 = `min(fine_cap, 취소되지 않은 fine.amount의 합)`. 상한이 없으면 합 그대로.
- 상한 도달 표시 = 상한이 있고 합이 상한 이상.
- 공동 기금 = 사람별 누적 벌금의 합.
- 순위 = APPROVED 인증이 있는 날 수가 많은 순 → 누적 벌금이 적은 순 → `joined_at`이 빠른 순.

### 할 수 있는 시기

| 행동 | 가능한 시기 |
|---|---|
| 인증 올리기, 면제 신청 | 시작일 ~ 종료일 |
| 반려, 면제 승인·거절 | 시작일 ~ 종료 다음 날 끝 |
| 그룹 참여 | 종료일까지 (20명 미만일 때) |
| 현황판·사진 보기 | 구성원이면 언제나. 반려된 사진은 올린 본인과 방장만 |
