# 화면 설계: 작심내기

Figma 파일과 화면별 노드, 프론트엔드가 옮길 디자인 기준을 적는다. 값이 Figma와 다르면 Figma가 기준이다.

- **Figma 파일**: https://www.figma.com/design/TGPXGzmjB9G0bweXZi5gUv (파일 키 `TGPXGzmjB9G0bweXZi5gUv`)
- **참고 디자인**: `designs/` 폴더의 PNG 5장. 색·여백·둥글기·글자 위계만 따랐고 로고와 그림은 쓰지 않았다.
- **글꼴**: Noto Sans KR (Regular 400, Medium 500, Bold 700)
- 밝은 화면 하나만 있다. 다크 모드는 없다.

## 페이지

| 페이지 | 노드 id | 내용 |
|---|---|---|
| Foundations | `0:1` (견본 프레임 `4:2`) | 색, 상태 표시 규칙, 글자, 여백, 둥글기와 크기, 그림자 |
| Components | `3:2` | 컴포넌트 19종, 아이콘 15개 |
| Screens | `9:2` | 화면 5개, 프레임 23장 |

## 색

Tailwind 4 `@theme`에 아래 CSS 변수로 넣는다.

| Figma 변수 | CSS 변수 | 값 | 쓰임 |
|---|---|---|---|
| bg/page | `--color-page` | #F2F4F6 | 화면 배경 |
| bg/surface | `--color-surface` | #FFFFFF | 카드, 입력 칸 |
| bg/subtle | `--color-subtle` | #F9FAFB | 비활성 입력, 대상 아님 칸 |
| bg/neutral | `--color-neutral` | #E5E8EB | 보조 버튼, 사진 자리 |
| bg/neutral-pressed | `--color-neutral-pressed` | #D1D6DB | 보조 버튼 눌림 |
| bg/scrim | `--color-scrim` | #191F28, 50% | 확인 창 뒤 막 |
| text/primary | `--color-ink` | #191F28 | 기본 글자 |
| text/secondary | `--color-ink-sub` | #4E5968 | 보조 글자 |
| text/tertiary | `--color-ink-mute` | #636E7B | 흐린 글자 |
| text/disabled | `--color-ink-disabled` | #B0B8C1 | 비활성, 자리 표시 |
| text/inverse | `--color-ink-inverse` | #FFFFFF | 진한 배경 위 글자 |
| accent/default | `--color-accent` | #1B64DA | 주 버튼, 링크, 오늘 강조 |
| accent/pressed | `--color-accent-pressed` | #1957C2 | 주 버튼 눌림 |
| accent/soft | `--color-accent-soft` | #E8F3FF | 오늘 칸, 안내 배경 |
| accent/bright | `--color-accent-bright` | #3182F6 | 장식용. 글자의 배경으로 쓰지 않는다 |
| border/divider | `--color-line` | #E5E8EB | 구분선 |
| border/default | `--color-line-default` | #D1D6DB | 빈 칸 테두리 |
| border/strong | `--color-line-strong` | #808A96 | 입력 칸 테두리 |
| status/success | `--color-success` | #0E7C3F | 인증 |
| status/success-soft | `--color-success-soft` | #E3F6EA | 인증 연한 배경 |
| status/danger | `--color-danger` | #D22030 | 미인증, 벌금, 오류 |
| status/danger-pressed | `--color-danger-pressed` | #B01825 | 위험 버튼 눌림 |
| status/danger-soft | `--color-danger-soft` | #FDECEE | 미인증·오류 연한 배경 |
| status/warning | `--color-warning` | #B84A00 | 반려 |
| status/warning-soft | `--color-warning-soft` | #FFF1E3 | 반려 연한 배경 |
| status/exempt | `--color-exempt` | #4E5968 | 면제 |
| status/exempt-soft | `--color-exempt-soft` | #E5E8EB | 면제 연한 배경 |

주 버튼의 파랑은 참고 디자인의 #3182F6보다 짙은 #1B64DA다. #3182F6 위 흰 글자는 대비가 3.7:1이라 프로젝터에서 흐려질 수 있어서다.

## 칸 상태

상태는 색만으로 구분하지 않고 기호나 글자를 함께 쓴다. 왼쪽 값은 API의 `DayStatus`다.

| DayStatus | BoardCell의 Status | 모양 |
|---|---|---|
| `CERTIFIED` | Certified | 초록 + ✓ |
| `MISSED` (지난 날) | Missed | 빨강 + ✕ |
| `MISSED` (오늘) | Today | 연파랑 + 파랑 2px 테두리 + 시계 |
| `REJECTED` | Rejected | 주황 + ! |
| `EXEMPT` | Exempt | 회색 + "면" |
| `NOT_APPLICABLE` | NotApplicable | 연회색 + – |
| `FUTURE` | Future | 흰 칸 + 옅은 테두리 |

사진이 있는 칸(`certificationId`가 있는 칸)은 오른쪽 위에 흰 점이 있고, 마우스를 올리면 2px 짙은 테두리가 생긴다.

## 글자

| 스타일 | 크기/줄 높이 | 비고 |
|---|---|---|
| Display/40 Bold | 40/48 | 자간 -0.5px. 가장 큰 금액 |
| Number/28 Bold | 28/36 | 자간 -0.3px |
| Code/28 Bold | 28/36 | 자간 4px. 초대 코드 |
| Title/22 Bold | 22/30 | 자간 -0.2px |
| Heading/18 Bold | 18/28 | `text-lg` |
| Body/16 Regular·Medium·Bold | 16/24 | `text-base` |
| Label/14 Regular·Medium·Bold | 14/20 | `text-sm` |
| Caption/12 Regular·Medium·Bold | 12/16 | `text-xs` |

## 여백, 둥글기, 크기, 그림자

- **여백**: 4px 단위. Figma의 `space/N`은 Tailwind 간격 숫자와 같다(`space/4` = `p-4` = 16px). 쓰는 값: 0, 4, 8, 12, 16, 20, 24, 32, 40, 48, 64px.
- **둥글기**: 칸 6px(`rounded-md`), 작은 것 8px(`rounded-lg`), 중간 12px(`rounded-xl`), 큰 것 16px(`rounded-2xl`), 카드 24px(`rounded-3xl`), 알약(`rounded-full`).
- **크기**: 현황판 칸 36px, 작은 버튼 높이 36px, 큰 버튼·입력 칸 높이 52px, 폰 머리말 56px, PC 머리말 64px, 테두리 1px, 포커스·오류 테두리 2px.
- **그림자**: 카드 `--shadow-card` = `0 2px 8px rgb(25 31 40 / 0.06)`, 창 `--shadow-dialog` = `0 8px 24px rgb(25 31 40 / 0.16)`.
- **화면 폭**: 768px(`md`) 미만은 폰 구성, 이상은 PC 구성이다.
- Tailwind 기본 색은 꺼 두었다. 위 표의 색만 쓴다.

## 컴포넌트

| 컴포넌트 | 노드 id | 변형 속성 | 글자 속성 |
|---|---|---|---|
| Button | `5:216` | Type(Primary, Secondary, Danger, Text), Size(Large, Small), State(Default, Pressed, Disabled, Loading) | Label, Show icon, Icon |
| Badge | `5:260` | Kind(인증, 미인증, 반려, 면제, 대기, 승인, 거절, 방장, 구성원, 대상 아님, 상한 도달, 취소(면제), 시작 전, 진행 중, 정리 기간, 종료) | 없음 |
| Input | `5:352` | Type(Text, Date, Won), State(Default, Focus, Error, Disabled) | Label, Value, Helper |
| Card | `6:22` | 없음 | Title, Show title |
| StatCard | `6:51` | Tone(Default, Emphasis), Size(Large, Small) | Title, Number, Unit, Caption |
| Header | `6:71` | Device(Mobile, Desktop) | Name |
| BoardCell | `6:100` | Status(위 표), Photo(Yes, No), State(Default, Hover) | 없음 |
| BoardRowHeader | `6:110` | Role(Member, Owner) | Name |
| BoardColumnHeader | `6:118` | State(Default, Today) | Weekday, Date |
| RankRow | `6:148` | Rank(Top, Default), Cap(No, Yes) | Rank number, Name, Days, Fine |
| Alert | `7:47` | Tone(Error, Info, Warning) | Message |
| GroupListItem | `7:201` | Phase(Upcoming, Active, Grace, Closed), Role(Owner, Member) | Goal, Period, Members |
| PhotoUpload | `7:266` | State(Empty, Uploading, Done, Rejected) | Time |
| FriendPhotoCard | `7:296` | State(Certified, Missed), Viewer(Member, Owner) | Name, Time |
| InviteCode | `7:314` | State(Default, Copied) | Code |
| EmptyState | `7:316` | 없음 | Title, Description, Show action |
| Dialog | `7:357` | Tone(Default, Danger) | Title, Body |
| ExemptionRow | `7:400` | Status(Pending, Approved, Rejected), Actions(Yes, No) | Name, Date, Reason |
| LedgerRow | `7:442` | Reason(Missed, Rejected), Cancelled(No, Yes) | Date, Name, Amount |

아이콘은 프레임 `5:2`에 있다(24px, 선 2px): Check, X, Alert, Info, Clock, Camera, Copy, Crown, Refresh, Image, Spinner, ChevronRight, Plus, Calendar, Users. 코드에서는 선 색을 `currentColor`로 둔다.

### 정한 것

- 순위 줄은 "인증 N일"과 벌금을 보여 준다. API의 `certifiedDays`, `totalFine`을 그대로 쓴다.
- 친구 사진 카드의 반려 버튼은 연회색 보조 버튼이다. 빨강 위험 버튼은 반려 확인 창에서만 쓴다.
- 면제 신청 폼은 Input(Date), Input(Text), Button으로 조립한다. 여러 줄 입력 칸은 없다.

### 화면을 그리며 추가한 컴포넌트

| 컴포넌트 | 노드 id | 변형 속성 | 글자 속성 |
|---|---|---|---|
| Input | `5:352` | State에 Filled 추가(값이 들어 있는 보통 상태) | Show helper 추가 |
| TodayHero | `8:185` | 없음 | Date, Goal, Fine, Count |
| BoardLegend | `8:198` | 없음 | 없음 |
| PhotoViewer | `8:272` | Viewer(Member, Owner) | Name, When |

카드는 Card 컴포넌트 대신 같은 값(흰 표면, 둥글기 24px, 카드 그림자)의 틀로 그렸다. 안쪽 여백은 폰 화면과 그룹 화면 20px, 현황판 24px이다.

## 화면

Screens 페이지(`9:2`)에 있다. 폰 프레임은 폭 360px, PC 프레임은 폭 1440px이다. 예시 문구와 오류 문장은 견본이고, 오류는 서버의 `message`를 그대로 보여 준다.

### `/login` 로그인

| 프레임 | 노드 id |
|---|---|
| 폰 · 기본 | `9:3` |
| 폰 · 오류 | `9:33` |
| PC · 기본 | `9:66` |

### `/signup` 가입

| 프레임 | 노드 id |
|---|---|
| 폰 · 기본 | `9:95` |
| 폰 · 오류 | `9:129` |
| PC · 기본 | `9:166` |

배치: 폰은 좌우 16px, 위아래 48px, 요소 간격 24px, 카드 안쪽 20px, 항목 간격 16px. PC는 폭 400px 카드를 화면 가운데에 둔다. 머리말은 없다.

### `/groups` 그룹 목록

| 프레임 | 노드 id |
|---|---|
| 폰 · 목록 | `9:201` |
| 폰 · 그룹 만들기 | `9:338` |
| 폰 · 만든 직후 | `9:403` |
| 폰 · 빈 상태 | `9:493` |
| PC · 목록 | `9:532` |
| PC · 그룹 만들기 | `9:645` |
| PC · 만든 직후 | `9:710` |
| PC · 빈 상태 | `9:800` |

- 배치: 폰은 좌우 16px, 위아래 20px, 카드 간격 16px, 목록 간격 12px. PC는 본문 최대 폭 720px 가운데 정렬, 위아래 40px, 구역 간격 24px, 그룹 카드 2열(간격 16px).
- "초대 코드로 참여"는 항상 보이는 카드다. "그룹 만들기"는 버튼을 누르면 폼 카드가 나온다.

### `/g/:groupId` 폰 화면

| 프레임 | 노드 id |
|---|---|
| 인증 전 | `10:581` |
| 인증한 뒤 | `10:693` |
| 반려됨 | `10:793` |
| 면제 신청 | `10:899` |
| 방장 | `10:1013` |
| 방장 · 반려 확인 창 | `10:1169` |

- 배치: 머리말과 오늘 영역(TodayHero)은 화면 폭 가득. 본문 좌우 16px, 위아래 20px, 구역 간격 24px. 친구 사진 2열(간격 16px).
- 오늘 영역의 배경은 위 55%가 `accent/default`, 그 아래가 `accent/bright`로 밝아진다. 흰 글자는 `accent/default` 구간에만 놓는다.
- "내 누적 벌금"은 `Today.myTotalFine`을 쓴다.

### `/g/:groupId/board` PC 현황판

| 프레임 | 노드 id |
|---|---|
| 20명 × 21일 | `12:1133` |
| 5명 × 14일 (시연 크기) | `12:3154` |
| 사진 크게 보기 (방장) | `12:3606` |

- 배치: 본문 바깥 여백 32px, 구역 간격 24px, 카드 안쪽 24px. 위에서부터 그룹 정보, 숫자 카드 4개 한 줄(간격 16px), 인증 현황 표, 벌금 순위와 정산 내역.
- 숫자 카드: 모인 기금(파랑 강조), 오늘 인증 n / 전체, 하루 벌금(상한은 설명 줄), 상한 도달 n명.
- 표: 행 머리 176px, 칸 36px, 칸 간격 4px, 열 머리 44px, 행 높이 40px. 20명 × 21일일 때 폭 1,016px, 높이 844px. 범례는 표 아래에 둔다.
- 표 카드 옆에 순위 카드가 들어갈 자리가 있으면 옆에 놓고(5명 크기), 없으면 표 아래에 순위와 정산 내역을 반씩 놓는다(20명 크기).
- 정산 내역이 길면 카드 안에서 스크롤한다.

### 그리지 않은 상태

아래는 기존 컴포넌트(Alert, PhotoUpload의 Uploading 등)로 조립한다.

- 그룹 기간이 아닐 때의 폰 화면 안내
- 구성원이 아닌 사람이 현황판에 들어왔을 때의 안내
- 초대 코드 오류(없는 코드, 종료된 그룹, 정원 초과)
- 사진 형식·크기 오류, 올리는 중인 화면
- 현황판에서 반려 확인 창이 뜬 장면(폰 화면과 같은 Dialog)
- 불러오는 중, 서버 오류 화면
