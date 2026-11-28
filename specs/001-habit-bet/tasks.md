---

description: "작심내기 구현 작업 목록"
---

# Tasks: 작심내기 (친구끼리 하는 습관 내기)

**Input**: Design documents from `/specs/001-habit-bet/`

**Prerequisites**: plan.md, spec.md, research.md, data-model.md, contracts/api.md, quickstart.md

**Tests**: 헌법 IV에 따라 벌금·상한·반려·면제·순위 규칙에는 자동 테스트 작업을 따로 둔다. 여기에 더해 사장님 지시(2026-11-26)로
**백엔드의 모든 작업은 TDD로 한다**(실패하는 테스트를 먼저 쓰고, 실패를 확인한 뒤 구현). 설정 파일과 프로젝트 생성은 예외다.
프론트엔드는 자동 테스트 없이 타입 검사·빌드와 quickstart.md의 손 검증으로 확인한다.

**Organization**: 명세의 User Story 순서(P1 → P8)대로 묶었다. 앞 단계의 검증 작업이 통과하기 전에는 다음 단계를 시작하지 않는다(헌법 I).

## Format: `[ID] [P?] [Story] Description`

- **[P]**: 다른 파일을 다루고, 끝나지 않은 작업에 기대지 않아 나란히 할 수 있는 작업
- **[Story]**: 그 작업이 속한 User Story (US1 ~ US8)
- 설명 맨 앞의 괄호는 맡을 직원이다: (백엔드), (프론트엔드), (디자인), (팀장)

## Path Conventions

- 백엔드: `backend/src/main/java/com/jaksim/`(아래에서 `…/jaksim/`으로 줄여 쓴다), 테스트는 `backend/src/test/java/com/jaksim/`
- 프론트엔드: `frontend/src/`
- 배포: `deploy/`
- 필드 규칙은 `data-model.md`가 기준이다. 작업 설명의 `테이블.필드` 표기는 그 문서의 정의를 가리킨다.
- API의 주소, 요청, 응답, 오류 코드는 `contracts/api.md`가 기준이다.
- 팀장의 단계별 검증 작업은 모두 `docker compose -f deploy/docker-compose.yml up -d --build`로 띄운 상태에서 한다(헌법 II: Docker로 실행되는 상태 유지).

---

## Phase 1: Setup (프로젝트 뼈대)

**Purpose**: 세 프로젝트를 만들고 Docker로 빈 앱이 뜨게 한다 (plan.md 0단계)

- [X] T001 (팀장) 루트 `.gitignore` 작성: `deploy/.env`, 사진 저장 폴더, `backend/build/`, `frontend/node_modules/`, `frontend/dist/`를 제외한다
- [X] T002 (백엔드) Spring Boot 프로젝트 생성 `backend/build.gradle`: Java 21, Gradle, Web·Security·Data JPA·Validation, MySQL 드라이버, 테스트용 H2, springdoc-openapi. Boot 버전에 맞는 springdoc 버전을 공식 문서에서 확인해 쓴다(research.md 1번). 기본 패키지는 `com.jaksim`
- [X] T003 [P] (프론트엔드) Vite + React + TypeScript 프로젝트 생성 `frontend/`: React Router, TanStack Query, Tailwind CSS 설치. `frontend/vite.config.ts`에서 개발 중 `/api`를 `http://localhost:8080`으로 넘긴다
- [X] T004 [P] (팀장) 배포 파일 작성: `deploy/docker-compose.yml`(nginx, backend, mysql, DB·사진 볼륨, 백엔드 포트는 `127.0.0.1:8080`에만 연다), `deploy/nginx.conf`(정적 파일, React 주소 fallback, `/api` 프록시, `/api/admin`은 404로 막음, 업로드 12MB), `deploy/frontend.Dockerfile`, `backend/Dockerfile`, `deploy/.env.example`(quickstart.md의 환경 변수 이름)
- [X] T005 (백엔드) `backend/src/main/resources/application.yml` 작성: MySQL 연결(환경 변수), `ddl-auto: update`, `open-in-view: false`, 업로드 한도 10MB, 사진 저장 폴더, `ADMIN_KEY`·`DEMO_PASSWORD`, springdoc 경로 `/api/swagger-ui`와 `/api/v3/api-docs`. 테스트용 `backend/src/test/resources/application.yml`은 H2 메모리 DB

---

## Phase 2: Foundational (모든 기능의 바탕)

**Purpose**: 모든 User Story가 기대는 공통 부분

**⚠️ CRITICAL**: 이 단계가 끝나야 User Story 작업을 시작할 수 있다. 단, T012(디자인)는 백엔드 작업을 막지 않는다

- [X] T006 [P] (백엔드) 한국 시간 시계 `…/jaksim/config/ClockConfig.java`: `Asia/Seoul`의 `Clock` 빈 하나를 만든다. 모든 날짜·시각 판단은 이 시계만 쓴다(research.md 6번)
- [X] T007 [P] (백엔드) 오류 응답 `…/jaksim/common/ApiException.java`, `…/jaksim/common/ErrorCode.java`, `…/jaksim/common/GlobalExceptionHandler.java`: contracts/api.md "공통"의 `{code, message}` 형식과 HTTP 상태 표를 따른다. 입력 검증 실패는 400, 파일 크기 초과는 413
- [X] T008 (백엔드) 사용자 엔티티 `…/jaksim/auth/User.java`, `…/jaksim/auth/UserRepository.java`: data-model.md의 `users.login_id`, `users.password_hash`, `users.display_name`, `users.created_at`
- [X] T009 (백엔드) 보안 설정 `…/jaksim/config/SecurityConfig.java`: 세션 쿠키(`HttpOnly`, `SameSite=Lax`), BCrypt, CSRF 토큰 끔, 로그인 안 한 요청은 401 JSON. 로그인 없이 허용: `/api/auth/signup`, `/api/auth/login`, `/api/swagger-ui/**`, `/api/v3/api-docs/**`, `/api/admin/**`(관리자 키로 따로 검사)
- [X] T010 [P] (프론트엔드) API 호출 공통 `frontend/src/api/client.ts`, `frontend/src/api/types.ts`: fetch 래퍼(쿠키 포함, 오류 응답의 `message`를 꺼냄, 401이면 로그인 화면으로), contracts/api.md의 응답 형식을 타입으로 옮긴다
- [X] T011 [P] (프론트엔드) 앱 틀 `frontend/src/App.tsx`, `frontend/src/main.tsx`, `frontend/src/components/RequireAuth.tsx`: plan.md "화면과 주소" 표의 주소 5개, QueryClient, 로그인하지 않으면 `/login`으로 보내는 보호 처리, 로그인한 화면 공통 머리말의 로그아웃 버튼(FR-002)
- [X] T012 [P] (디자인) Figma에 색·글자·여백 기준과 화면 5개(로그인·가입, 그룹 목록, 폰 화면, PC 현황판)를 그린다. 사장님의 참고 디자인을 받은 뒤 시작한다. 폰 화면은 폭 360px, 현황판의 달력형 표는 20명 × 3주까지 보이게 한다. Figma 주소와 화면별 노드를 `specs/001-habit-bet/design.md`에 적는다
- [X] T013 (팀장) 뼈대 확인: `docker compose -f deploy/docker-compose.yml up -d --build`로 빈 화면과 `/api/swagger-ui`가 뜨는지 확인한다

**Checkpoint**: 빈 앱이 Docker로 뜬다. User Story 작업을 시작할 수 있다

---

## Phase 3: User Story 1 - 가입하고 그룹을 만들어 친구를 초대한다 (Priority: P1) 🎯 MVP

**Goal**: 가입·로그인, 그룹 만들기, 초대 코드로 참여, 내 그룹 목록

**Independent Test**: 계정 두 개로 한쪽은 그룹을 만들고 다른 쪽은 초대 코드로 들어와, 구성원 목록에 두 사람이 보인다 (quickstart.md 1~3)

- [X] T014 [US1] (백엔드) 계정 API `…/jaksim/auth/AuthService.java`, `…/jaksim/auth/AuthController.java`: contracts/api.md "계정"의 네 주소. 입력 규칙은 data-model.md `users.login_id`, `users.password_hash`, `users.display_name`
- [X] T015 [US1] (백엔드) 그룹·구성원 엔티티 `…/jaksim/group/BetGroup.java`, `…/jaksim/group/Membership.java`와 각 Repository: data-model.md의 `bet_group.goal`, `bet_group.start_date`, `bet_group.end_date`, `bet_group.daily_fine`, `bet_group.fine_cap`, `bet_group.invite_code`, `bet_group.owner_id`, `bet_group.last_settled_date`, `bet_group.created_at`, `membership.group_id`, `membership.user_id`, `membership.role`, `membership.joined_at`, `membership.joined_date`. `BetGroupRepository`에 행을 잠그며 읽는 조회(`FOR UPDATE`)를 둔다(data-model.md "잠금 규칙")
- [X] T016 [US1] (백엔드) 권한 검사 `…/jaksim/common/GroupAccess.java`: 로그인한 사용자가 그 그룹의 구성원인지, 방장인지 검사해 아니면 403. 이후 모든 그룹 API가 이것을 쓴다(FR-010)
- [X] T017 [US1] (백엔드) 그룹 서비스 `…/jaksim/group/GroupService.java`, `…/jaksim/group/GroupPhase.java`: 그룹 만들기(FR-005, FR-006의 입력 규칙), 8자리 초대 코드 만들기(FR-007), 참여(그룹 행 잠금 → 이미 구성원이면 그대로, 종료·20명이면 409), 내 그룹 목록, 상세. `phase` 계산은 contracts/api.md의 네 값
- [X] T018 [US1] (백엔드) 그룹 API `…/jaksim/group/GroupController.java`, `…/jaksim/group/dto/`: contracts/api.md "그룹"의 네 주소와 `GroupSummary`, `GroupDetail`, `Member`
- [X] T019 [P] [US1] (프론트엔드) 로그인·가입 화면 `frontend/src/pages/LoginPage.tsx`, `frontend/src/pages/SignupPage.tsx`: 오류 문장을 그대로 보여 준다. design.md의 설계를 따른다
- [X] T020 [US1] (프론트엔드) 그룹 목록 화면 `frontend/src/pages/GroupsPage.tsx`: 내 그룹 목록, 그룹 만들기 폼(목표, 시작일, 종료일, 하루 벌금, 비워 둘 수 있는 벌금 상한), 초대 코드 입력, 만든 뒤 초대 코드 표시. 그룹을 고르면 `/g/:groupId`로 간다
- [X] T021 [US1] (팀장) quickstart.md 1~3번 검증. Swagger 화면 `/api/swagger-ui`에서 계정·그룹 API가 contracts/api.md와 같은지도 확인하고, 다르면 `specs/001-habit-bet/contracts/api.md`를 먼저 고친다

**Checkpoint**: 가입부터 초대 코드 참여까지 동작한다

---

## Phase 4: User Story 2 - 폰으로 오늘의 인증 사진을 올린다 (Priority: P2)

**Goal**: 폰 화면에서 오늘 상태를 보고 사진을 올리며, 친구들의 오늘 사진을 본다

**Independent Test**: 폰 크기 화면에서 사진을 올리면 "오늘 인증 완료"로 바뀌고 사진이 보인다 (quickstart.md 4~5)

- [X] T022 [US2] (백엔드) 인증 엔티티 `…/jaksim/certification/Certification.java`, `…/jaksim/certification/CertificationRepository.java`: data-model.md의 `certification.membership_id`, `certification.cert_date`, `certification.photo_path`, `certification.content_type`, `certification.status`, `certification.uploaded_at`, `certification.rejected_at`
- [X] T023 [P] [US2] (백엔드) 사진 저장 `…/jaksim/certification/PhotoStorage.java`: 무작위 파일 이름으로 저장·읽기·삭제. 파일 앞부분 바이트로 JPEG·PNG·WebP인지 확인하고 아니면 400(FR-013)
- [X] T024 [P] [US2] (백엔드) 날짜 칸 상태 계산 `…/jaksim/board/DayStatusCalculator.java`, `…/jaksim/board/DayStatus.java`: data-model.md "날짜 한 칸의 상태" 표를 DB에 기대지 않는 순수 함수로 만든다. 승인된 면제 여부는 인자로 받는다(US8 전까지는 항상 거짓)
- [X] T025 [US2] (백엔드) 인증 올리기 `…/jaksim/certification/CertificationService.java`: data-model.md "잠금 규칙"의 순서를 지킨다(파일 먼저 저장 → 그룹 행 잠금 → 시계 → 기간·중복 검사 → 저장, 실패하면 파일 삭제). 기간 밖과 이미 인증한 날은 409(FR-012). 사진 읽기는 같은 그룹 구성원만(FR-010)
- [X] T026 [US2] (백엔드) 폰 화면 API `…/jaksim/certification/CertificationController.java`, `…/jaksim/board/TodayService.java`, `…/jaksim/board/TodayController.java`: contracts/api.md "폰 화면"의 `today`, 인증 올리기, 사진 내려 주기와 `Today`, `TodayEntry`, `Certification`. `myRejections`는 빈 목록으로 둔다(US6에서 채운다)
- [X] T027 [P] [US2] (프론트엔드) 사진 줄이기 `frontend/src/lib/resizeImage.ts`: canvas로 긴 변 1600px 이하의 JPEG로 바꾼다. 바꾸지 못하면 원본을 그대로 올린다(research.md 3번)
- [X] T028 [US2] (프론트엔드) 폰 화면 `frontend/src/pages/GroupPhonePage.tsx`, `frontend/src/components/PhotoUpload.tsx`, `frontend/src/components/TodayFeed.tsx`: 목표, 내 오늘 상태, 사진 올리기, 친구들의 오늘 사진과 미인증자, 기간이 아니면 안내. 폭 360px에서 가로 스크롤이 없어야 한다(FR-015). 현황판으로 가는 링크를 둔다
- [X] T029 [US2] (팀장) quickstart.md 4~5번 검증

**Checkpoint**: 폰 화면에서 인증이 된다

---

## Phase 5: User Story 3 - PC 현황판에서 그룹 현황을 본다 (Priority: P3)

**Goal**: 달력형 표, 순위, 누적 벌금, 공동 기금, 정산 내역을 한 화면에서 본다. 시연 데이터를 만든다

**Independent Test**: 시연 그룹의 현황판이 기록과 일치하게 보인다 (quickstart.md 6~8-1). 이 단계에서 벌금은 모두 0원이다. 벌금·정산 내역의 실제 값(spec.md US3 시나리오 3, 4)은 US4에 기대므로 T041에서 확인한다(헌법 I)

- [X] T030 [US3] (백엔드) 벌금 엔티티 `…/jaksim/fine/Fine.java`, `…/jaksim/fine/FineRepository.java`: data-model.md의 `fine.membership_id`, `fine.fine_date`, `fine.amount`, `fine.reason`, `fine.cancelled`, `fine.cancelled_at`, `fine.created_at`. (membership_id, fine_date) 유일 제약을 건다
- [X] T031 [P] [US3] (백엔드) 누적 벌금과 순위 계산 `…/jaksim/fine/FineTotals.java`, `…/jaksim/board/RankingCalculator.java`: data-model.md "누적 벌금, 공동 기금, 순위"를 순수 함수로 만든다(상한 적용, 상한 도달 여부, 순위의 세 단계 정렬)
- [X] T032 [US3] (백엔드) 현황판 API `…/jaksim/board/BoardService.java`, `…/jaksim/board/BoardController.java`, `…/jaksim/board/dto/`: contracts/api.md "PC 현황판"의 `Board`. T024의 상태 계산과 T031의 계산을 쓴다
- [X] T033 [US3] (백엔드) 운영자 키 검사와 시연 데이터 `…/jaksim/admin/AdminKeyFilter.java`, `…/jaksim/admin/AdminController.java`, `…/jaksim/admin/DemoSeedService.java`, 견본 그림 `backend/src/main/resources/demo-photos/`: contracts/api.md "시연 데이터의 내용" 가운데 기간, 사람(방장은 가상 구성원), 벌금 설정, 기간 중 참여자, 견본 사진, 인증 기록까지 만든다. 벌금·반려·면제는 넣지 않는다(각각 US4, US6, US8에서 더한다). 다시 실행하면 지우고 새로 만든다
- [X] T034 [US3] (프론트엔드) 현황판 `frontend/src/pages/BoardPage.tsx`, `frontend/src/components/CalendarTable.tsx`, `frontend/src/components/Ranking.tsx`, `frontend/src/components/FineSummary.tsx`, `frontend/src/components/Ledger.tsx`, `frontend/src/components/PhotoModal.tsx`: 여섯 가지 칸 상태를 색과 글자로 구분하고, 인증된 칸을 누르면 사진을 보여 준다. 구성원이 아니면 접근할 수 없다는 안내를 보여 준다. 금액 표시는 `frontend/src/lib/format.ts`
- [X] T035 [US3] (팀장) quickstart.md 6~8-1번 검증 (벌금 칸은 0원)

**Checkpoint**: 현황판에서 인증 현황과 순위가 보인다

---

## Phase 6: User Story 4 - 빠진 날의 벌금이 자동으로 쌓인다 (Priority: P4)

**Goal**: 자정 정산으로 미인증자에게 벌금이 붙고, 여러 번 실행해도 결과가 같다

**Independent Test**: 정산하지 않은 날이 있는 시연 그룹에서 정산을 실행하면 미인증자에게만 벌금이 붙고, 다시 실행해도 그대로다 (quickstart.md 9, 9-1, 10)

### Tests for User Story 4 (헌법 IV가 요구)

- [X] T036 [P] [US4] (백엔드) 순수 계산 테스트 `backend/src/test/java/com/jaksim/board/DayStatusCalculatorTest.java`, `backend/src/test/java/com/jaksim/fine/FineTotalsTest.java`, `backend/src/test/java/com/jaksim/board/RankingCalculatorTest.java`: 상태 표의 일곱 줄, 상한 유무와 상한 도달, 순위 동점 처리(spec.md US3 시나리오 2, FR-017)
- [X] T037 [US4] (백엔드) 정산 테스트 `backend/src/test/java/com/jaksim/fine/SettlementServiceTest.java`: 고정 시계로 spec.md US4 시나리오 1~5와 Edge Case를 확인한다. 미인증자만 벌금, 두 번 실행해도 같음, 시작 전·종료 뒤 벌금 없음, 기간 중 참여자는 참여한 날부터, 빠진 날 따라잡기, 자정 직전에 올리기 시작해 자정 뒤에 도착한 사진은 도착한 날의 인증이 되고 전날은 미인증, 종료일의 벌금이 종료 다음 날 정산에서 붙음, `last_settled_date`가 비어 있을 때, 오늘은 정산하지 않음

### Implementation for User Story 4

- [X] T038 [US4] (백엔드) 벌금 맞추기 `…/jaksim/fine/FineReconciler.java`: data-model.md "벌금 맞추기 (reconcile)" 규칙 그대로. 승인된 면제 여부는 인자로 받는다(US8 전까지 거짓). 벌금 금액은 `bet_group.daily_fine`
- [X] T039 [US4] (백엔드) 정산 `…/jaksim/fine/SettlementService.java`, `…/jaksim/config/SettlementSchedule.java`: data-model.md "정산 대상 날짜"와 "잠금 규칙". 그룹 하나당 트랜잭션 하나, 그룹을 phase로 거르지 않음, 어제까지만, 끝나면 `bet_group.last_settled_date` 갱신. 한국 시간 00:00 예약 실행과 서버 시작 때 한 번 실행
- [X] T040 [US4] (백엔드) 운영자 정산 API와 시연 데이터 완성 `…/jaksim/admin/AdminController.java`, `…/jaksim/admin/DemoSeedService.java`: `POST /api/admin/settle`(오늘 이후 날짜는 400), 시연 데이터가 정산 함수를 불러 벌금을 만들게 하고 `unsettledDays`를 받는다. 상한에 닿는 사람이 한 명 나오게 기록을 맞춘다
- [X] T041 [US4] (팀장) `cd backend && ./gradlew test` 통과 확인과 quickstart.md 9, 9-1, 10번 검증. 현황판의 누적 벌금·공동 기금·정산 내역이 실제 값으로 보이는지도 확인한다(spec.md US3 시나리오 3, 4)

**Checkpoint**: 필수 기능 네 가지가 모두 동작한다

---

## Phase 7: User Story 5 - 인증하면 현황판이 새로고침 없이 바뀐다 (Priority: P5)

**Goal**: 변화가 생기면 열려 있는 화면이 3초 안에 바뀐다

**Independent Test**: 현황판을 띄워 두고 다른 창에서 사진을 올리면 현황판이 조작 없이 바뀐다 (quickstart.md 11~12-2)

- [X] T042 [US5] (백엔드) SSE 연결 `…/jaksim/realtime/GroupEventHub.java`, `…/jaksim/realtime/EventsController.java`: contracts/api.md "실시간 알림". 그룹별 연결 목록, 연결 직후 `retry: 2000`, 30초마다 `: ping`, 구성원만 연결
- [X] T043 [US5] (백엔드) 커밋 뒤 알림 `…/jaksim/realtime/GroupChangedEvent.java`, `…/jaksim/realtime/GroupChangedListener.java`: 트랜잭션이 커밋된 뒤에만 `changed`를 보낸다. 그룹 참여(`GroupService`), 인증 올리기(`CertificationService`), 정산(`SettlementService`, 벌금 0건이어도 그룹마다)에 이벤트 발행을 넣는다
- [X] T044 [P] [US5] (팀장) `deploy/nginx.conf`에 `/api/groups/*/events` 설정 추가: 버퍼링 끔, 읽기 제한 시간 늘림
- [X] T045 [US5] (프론트엔드) 알림 구독 `frontend/src/api/useGroupEvents.ts`: `changed`를 받거나 연결이 다시 열리면 그 그룹의 조회를 다시 불러온다. 연결이 닫히면 2초 뒤 직접 다시 열고, `/api/auth/me`가 401이면 로그인 화면으로 보낸다. `frontend/src/pages/GroupPhonePage.tsx`와 `frontend/src/pages/BoardPage.tsx`에 연결한다
- [X] T046 [US5] (팀장) quickstart.md 11, 12, 12-1, 12-2번 검증

**Checkpoint**: 폰에서 올리면 현황판이 바로 바뀐다. 발표 시연의 핵심 장면이 된다

---

## Phase 8: User Story 6 - 방장이 인증 사진을 반려한다 (Priority: P6)

**Goal**: 방장이 인증을 "인정 안 함"으로 되돌리고, 반려된 사람은 그 사실을 보고 다시 올린다

**Independent Test**: 방장이 반려하면 칸이 "반려"가 되고 구성원에게 반려 안내와 다시 올리기가 보인다 (quickstart.md 13~14)

- [X] T047 [US6] (백엔드) 반려 테스트 `backend/src/test/java/com/jaksim/certification/RejectionTest.java`: spec.md US6 시나리오 1~7, 9와 Edge Case. 오늘 반려 뒤 재업로드, 재업로드 없이 자정이 지나면 사유 `REJECTED`, 지난 날짜 반려는 바로 벌금, 정산 전에 반려해도 벌금은 한 번, 방장 본인 인증과 방장이 아닌 사람의 반려는 거부, 종료 다음 날까지만 가능, 상한에 닿은 사람은 기록만 남고 누적은 그대로
- [X] T048 [US6] (백엔드) 반려 `…/jaksim/certification/CertificationService.java`, `…/jaksim/certification/CertificationController.java`, `…/jaksim/board/TodayService.java`: `POST /api/certifications/{certId}/reject`(그룹 행 잠금 → 권한·기간 검사 → `certification.status`와 `certification.rejected_at` 변경 → `FineReconciler` 호출 → 알림). `Certification.canReject`와 `Today.myRejections`를 채운다. 반려된 사진은 올린 본인과 방장만 볼 수 있게 사진 읽기 권한을 좁히고, 현황판의 `REJECTED` 칸은 방장에게만 `certificationId`를 내려 준다(contracts/api.md). 시연 데이터에 반려된 인증 1건을 더한다(`…/jaksim/admin/DemoSeedService.java`)
- [X] T049 [US6] (프론트엔드) 반려 화면 `frontend/src/components/TodayFeed.tsx`, `frontend/src/components/PhotoModal.tsx`, `frontend/src/pages/GroupPhonePage.tsx`: `canReject`가 참일 때만 반려 버튼(누르기 전 확인), 반려된 구성원에게 반려 안내와 다시 올리기, 지난 반려 목록
- [X] T050 [US6] (팀장) `./gradlew test` 통과 확인과 quickstart.md 13~14번 검증

**Checkpoint**: 반려가 벌금과 현황판에 반영된다

---

## Phase 9: User Story 7 - 벌금이 상한을 넘지 않는다 (Priority: P7)

**Goal**: 누적 벌금이 상한에서 멈추고, 상한과 상한 도달이 화면에 보인다 (상한 입력은 US1에서 만들었다)

**Independent Test**: 상한이 있는 그룹에서 상한을 넘게 빠져도 누적 벌금이 상한에서 멈춘다 (quickstart.md 15)

- [X] T051 [P] [US7] (백엔드) 상한 테스트 `backend/src/test/java/com/jaksim/fine/FineCapTest.java`: spec.md US7 시나리오 1~6. 상한보다 작은 하루 벌금 차이로 남았을 때, 벌금 취소 뒤 다시 계산, 상한이 하루 벌금보다 작으면 그룹 만들기 거부(data-model.md `bet_group.fine_cap`)
- [X] T052 [US7] (프론트엔드) 상한 표시 `frontend/src/components/FineSummary.tsx`, `frontend/src/pages/GroupPhonePage.tsx`, `frontend/src/pages/BoardPage.tsx`: 그룹 정보에 상한 표시, 현황판에 "상한 도달" 표시 (입력 칸은 T020에서 만들었다)
- [X] T053 [US7] (팀장) `./gradlew test` 통과 확인과 quickstart.md 15번 검증

**Checkpoint**: 상한이 화면과 계산에 반영된다

---

## Phase 10: User Story 8 - 사정이 있는 날은 면제받는다 (Priority: P8)

**Goal**: 구성원이 면제를 신청하고 방장이 승인하면 그날은 벌금이 붙지 않는다

**Independent Test**: 오늘 날짜로 면제를 신청하고 방장이 승인하면 그 칸이 "면제"가 된다 (quickstart.md 16~17)

**시간이 모자라면 이 단계를 통째로 뺀다 (헌법 I). 빼더라도 앞 단계들은 그대로 동작한다**

- [X] T054 [US8] (백엔드) 면제 엔티티 `…/jaksim/exemption/Exemption.java`, `…/jaksim/exemption/ExemptionRepository.java`: data-model.md의 `exemption.membership_id`, `exemption.exempt_date`, `exemption.reason`, `exemption.status`, `exemption.created_at`, `exemption.decided_at`
- [X] T055 [US8] (백엔드) 면제 테스트 `backend/src/test/java/com/jaksim/exemption/ExemptionTest.java`: spec.md US8 시나리오 1~7과 Edge Case. 승인된 날은 벌금 없음, 대기 중 자정이 지나면 벌금, 나중에 승인하면 벌금 취소, 지난 날짜·중복·인증한 날 신청 거부, 거절 뒤 재신청, 방장 본인은 바로 승인, 면제된 날의 인증이 반려되면 벌금 없이 면제 표시(US6 시나리오 8), 종료 다음 날이 지나면 대기 신청은 거절로 취급, 상한과 겹칠 때(US7 시나리오 6)
- [X] T056 [US8] (백엔드) 면제 서비스와 API `…/jaksim/exemption/ExemptionService.java`, `…/jaksim/exemption/ExemptionController.java`: contracts/api.md "사정 면제"의 네 주소. 모든 변경은 그룹 행 잠금 뒤에 하고, 승인하면 `FineReconciler`를 부르고, 변경마다 알림을 보낸다
- [X] T057 [US8] (백엔드) 면제 연결 `…/jaksim/fine/SettlementService.java`, `…/jaksim/certification/CertificationService.java`, `…/jaksim/board/BoardService.java`, `…/jaksim/board/TodayService.java`, `…/jaksim/admin/DemoSeedService.java`: 정산·반려·현황판·오늘 화면이 승인된 면제를 실제로 조회해 넘기게 한다(지금까지 거짓으로 넘기던 인자). 시연 데이터에 승인된 면제 1건을 더한다
- [X] T058 [US8] (프론트엔드) 면제 화면 `frontend/src/components/ExemptionSection.tsx`, `frontend/src/pages/GroupPhonePage.tsx`: 면제 신청 폼(날짜, 사유), 내 신청 목록과 상태, 방장에게만 보이는 대기 목록과 승인·거절 버튼
- [X] T059 [US8] (팀장) `./gradlew test` 통과 확인과 quickstart.md 16~17번 검증

**Checkpoint**: 여덟 가지 기능이 모두 동작한다

---

## Phase 11: 배포와 발표 준비 (2026-11-30까지)

**Purpose**: 기능을 마친 뒤 AWS에 올리고 실제 폰으로 확인한다 (헌법 II, plan.md 9단계)

**⚠️ 요금이 나오는 자원을 만들기 전에 사장님께 알린다. VPC 대역은 `80.80.0.0/16`이다(과제 안내의 A / 8 / 7은 분반이고 사장님은 8반. 2026-11-28 확인)**

- [ ] T060 (팀장) 배포 절차 문서 `deploy/README.md`: VPC, 공개 서브넷, 인터넷 게이트웨이, 라우팅 표, 보안 그룹(80번은 모두, 22번은 내 IP), EC2, 고정 IP를 만드는 순서와 발표 뒤 삭제 순서를 적는다
- [ ] T061 (팀장) 사장님 AWS 계정에서 `deploy/README.md`대로 자원을 만든다. 인스턴스 종류는 계정의 무료 조건을 확인해 고르고, 메모리가 1GB급이면 스왑 2GB를 잡는다
- [ ] T062 (팀장) 서버용 설정과 배포 `deploy/docker-compose.yml`: JVM과 MySQL의 메모리 한도를 넣고, EC2의 CPU 종류에 맞춰 이미지를 빌드해 `docker save`와 `scp`로 옮긴 뒤 띄운다. 서버의 `deploy/.env`는 직접 만든다
- [ ] T063 (팀장) quickstart.md "배포 뒤 확인": 배포된 주소에서 1, 4, 6, 11번과 Swagger 화면을 확인한다. 실제 폰에서 사진 올리기(아이폰은 HEIC 사진이 줄여져 올라가는지)를 확인한다
- [ ] T064 (팀장) 발표 준비: 배포된 서버에 `demo-seed`를 실행하고 quickstart.md "발표 시연 흐름"을 2분 안에 끝내는지 재 본다(SC-006). 폰을 못 쓸 때를 대비해 폰 크기로 줄인 창으로도 해 본다

---

## Phase 12: Polish

- [X] T065 [P] (프론트엔드) 화면 전체 점검 `frontend/src/`: 폭 360px에서 가로 스크롤 없음, 불러오는 중·빈 상태·오류 상태 표시, design.md의 설계와 어긋난 곳 수정
- [ ] T066 [P] (팀장) 프로젝트 소개 `README.md`: 서비스 소개, 화면 캡처, 구성도, 실행 방법, Swagger 주소 (포트폴리오와 발표 자료용)
- [ ] T067 (팀장) quickstart.md의 검증 시나리오 전체를 처음부터 다시 실행하고 `specs/001-habit-bet/quickstart.md`를 실제와 맞게 고친다

---

## Dependencies & Execution Order

### Phase Dependencies

- **Phase 1 → Phase 2 → Phase 3(US1)** 순서로 진행한다.
- **User Story는 P1 → P8 순서로 하나씩** 끝낸다. 헌법 I에 따라 앞 단계의 검증 작업(T021, T029, T035, T041, T046, T050, T053, T059)이 통과해야 다음으로 넘어간다.
- **Phase 11(배포)**은 만들기로 한 User Story가 모두 끝난 뒤 시작하고 2026-11-30까지 마친다.

### User Story Dependencies

| Story | 기대는 것 |
|---|---|
| US1 | Phase 2 |
| US2 | US1 (그룹과 구성원) |
| US3 | US2 (인증 기록, 상태 계산) |
| US4 | US3 (벌금 엔티티, 누적 계산, 시연 데이터) |
| US5 | US2, US3 (다시 불러올 화면), US4 (정산 알림) |
| US6 | US4 (벌금 맞추기), US5 (알림) |
| US7 | US4 (계산은 US4, 입력 칸은 US1에서 이미 반영됨. 표시와 테스트만) |
| US8 | US4, US6 (면제된 날의 반려) |

### 디자인과 프론트엔드

- T012(Figma)는 사장님의 참고 디자인을 받아야 시작한다.
- 화면 작업(T019, T020, T028, T034, T049, T052, T058)은 T012에서 해당 화면의 설계가 나온 뒤에 한다.
- 백엔드 작업은 디자인을 기다리지 않는다. 설계가 늦어지면 백엔드는 한 단계까지 앞서갈 수 있다. 앞서간 단계의 검증은 화면이 나온 뒤에 하고, 그 검증이 통과하기 전에는 더 앞서가지 않는다(헌법 I).

### Parallel Opportunities

- **Phase 1**: T002(백엔드), T003(프론트엔드), T004(팀장)는 서로 다른 폴더라 나란히 할 수 있다.
- **Phase 2**: T006·T007(백엔드), T010·T011(프론트엔드), T012(디자인)는 나란히 할 수 있다.
- **각 User Story**: 백엔드 작업과 프론트엔드 작업은 contracts/api.md를 기준으로 나란히 할 수 있다. 화면은 API가 끝나기 전에는 타입에 맞춘 가짜 응답으로 만든다.

### Parallel Example: User Story 2

```text
백엔드:     T022 → T023, T024 (나란히) → T025 → T026
프론트엔드: T027 → T028           (백엔드와 나란히)
팀장:       T029                  (둘 다 끝난 뒤)
```

---

## Implementation Strategy

### MVP와 시연 가능 지점

1. **US1 ~ US4 (Phase 1~6)**: 필수 기능. 여기까지 끝나면 서비스로서 성립한다.
2. **US5 (Phase 7)**: 발표의 핵심 장면(폰에서 올리면 현황판이 바뀜)이 완성된다. **최소한 여기까지는 끝내고 배포한다.**
3. **US6 → US7 → US8**: 남은 시간만큼 더한다. US8부터 뺀다.

### 일정 기준 (혼자 + AI 직원, 2026-12-01 발표)

| 날짜 | 목표 |
|---|---|
| 11-26 (목) | 문서 완료, Phase 1~2 |
| 11-27 (금) | US1, US2 |
| 11-28 (토) | US3, US4, US5 |
| 11-29 (일) | US6, US7, US8 |
| 11-30 (월) | 배포, 실제 폰 확인, 리허설 |
| 12-01 (화) | 발표 |

- 11-29 저녁에 끝나지 않은 User Story는 통째로 빼고 배포로 넘어간다.
- 이 일정은 팀장의 추정이다. 실제 속도에 따라 하루 단위로 다시 본다.
