# Implementation Plan: 작심내기 (친구끼리 하는 습관 내기)

**Branch**: `001-habit-bet` | **Date**: 2026-11-26 | **Spec**: [spec.md](./spec.md)

**Input**: Feature specification from `/specs/001-habit-bet/spec.md`

**Note**: git 저장소는 만들었고(2026-11-26) 아직 커밋은 없다. `001-habit-bet`은 기능 폴더 이름이며 같은 이름의 브랜치는 없다.

## Summary

친구끼리 목표에 벌금을 걸고 사진으로 인증하는 웹 서비스를 만든다. 폰 브라우저용 인증 화면과 PC용 현황판을
React 앱 하나로 만들고, Spring Boot API가 계정·그룹·인증·벌금·면제를 처리한다. 벌금은 "한 구성원의 한 날짜를
맞추는 함수" 하나로 계산해 자정 정산, 반려, 면제 승인에서 똑같이 쓴다. 화면 실시간 반영은 SSE 알림을 받으면
데이터를 다시 불러오는 방식이다. 기능을 모두 만든 뒤 AWS의 직접 만든 VPC 안 EC2 한 대에 Docker Compose로 배포한다.

기술 선택의 이유와 버린 대안은 [research.md](./research.md)에 있다.

## Technical Context

**Language/Version**: 백엔드 Java 21, 프론트엔드 TypeScript (Node 22로 빌드)

**Primary Dependencies**: Spring Boot(Web, Security, Data JPA, Validation), springdoc-openapi(Swagger 화면),
React, Vite, React Router, TanStack Query, Tailwind CSS. 정확한 버전은 프로젝트를 만들 때 최신 안정판으로 정한다(research.md 1번)

**Storage**: MySQL 8(Docker 컨테이너, 볼륨), 인증 사진은 서버 디스크(Docker 볼륨)

**Testing**: JUnit 5 + Spring Boot Test, 고정 시계와 H2 메모리 DB. 프론트엔드는 타입 검사와 빌드, quickstart 손 검증

**Target Platform**: AWS EC2(Linux) 한 대의 Docker Compose. 사용자는 폰·PC의 최신 브라우저

**Project Type**: 웹 애플리케이션 (backend + frontend)

**Performance Goals**: 인증이 열린 화면에 3초 안에 반영(SC-003), 5인·2주 현황판이 2초 안에 표시(SC-005),
사진 인증이 30초 안에 완료(SC-002)

**Constraints**: 혼자 개발, 2026-11-30까지 배포와 확인 완료, 12-01 발표. 사진 10MB 이하. 한국 시간 기준.
서버 한 대(세션과 SSE 연결을 메모리에 둔다). AWS 무료 사용 범위 우선

**Scale/Scope**: 그룹당 20명 이하, 동시 사용자 수십 명 이하. 화면 5개, API 약 20개, 테이블 6개

**미정 사항** (계획을 막지는 않는다, 배포 전에 확정):

- VPC 대역: `80.80.0.0/16`. 과제 안내의 표기(A / 8 / 7)는 분반이고 사장님은 8반이다(2026-11-28 확인)
- EC2 인스턴스 종류: 배포 직전에 사장님 AWS 계정의 무료 조건을 확인하고 정한다

## Constitution Check

*GATE: Must pass before Phase 0 research. Re-check after Phase 1 design.*

헌법 3.0.0 기준. 설계 전과 설계 후(Phase 1 뒤) 두 번 확인했고 결과는 같다.

| 원칙 | 확인한 내용 | 결과 |
|---|---|---|
| I. 완성도 우선 | 아래 "만드는 순서"가 명세의 P1 → P8 순서를 따른다. 범위 밖 기능(결제, 알림, 소셜 로그인 등)이 설계에 없다. 사정 면제(P8)는 테이블·API·화면이 따로 떨어져 있어 통째로 뺄 수 있다 | 통과 |
| II. 혼자 시연할 수 있는 상태 유지 | 기능 완성 후 배포, 11-30까지 확인. `deploy/docker-compose.yml`로 로컬에서 배포와 같은 모습으로 실행. 시연 데이터는 `demo-seed` 한 번. 폰 화면은 폭 360px PC 창에서도 동작 | 통과 |
| III. 단순함 | 서버 한 대, 컨테이너 3개. 추가한 라이브러리마다 요구사항을 적었다(research.md 3, 5, 8번). S3, RDS, 로드밸런서, WebSocket, JWT, 전역 상태 라이브러리를 쓰지 않는다 | 통과 |
| IV. 벌금 계산의 정확성 | 규칙이 reconcile 함수 한 곳에 있고 여러 번 실행해도 결과가 같다. 그룹 행 잠금으로 겹쳐 실행돼도 틀어지지 않는다. 오늘 이후는 정산하지 않는다. 금액은 정수. 시계는 `Asia/Seoul` 하나. 명세의 벌금 관련 시나리오와 Edge Case마다 자동 테스트를 둔다 | 통과 |
| V. 비공개와 보안 기본 | 모든 그룹 API와 사진 API가 서버에서 구성원 여부를 검사한다. 비밀번호는 BCrypt. 비밀 값은 `deploy/.env`에만 두고 저장소에 올리지 않는다. 보안 그룹은 80번과 내 IP의 22번만 연다 | 통과 |
| 기술과 배포 제약 | Spring Boot + Docker + Swagger, React, EC2 직접 배포, 직접 만든 VPC. 결제·외부 AI 없음. 요금이 나오는 자원은 만들기 전에 사장님께 알린다 | 통과 (VPC 대역만 미정) |

위반 사항이 없어 Complexity Tracking은 비워 둔다.

**알고 받아들인 약점** (헌법 위반은 아니지만 기록해 둔다):

- HTTP로 서비스한다. 도메인 없이 IP로 시연하기 때문이며, 비밀번호가 암호화되지 않은 채 전송된다. 시연용 계정만 쓰는 것을 전제로 한다.
- CSRF 토큰 없이 `SameSite=Lax` 쿠키에 기댄다(research.md 4번).
- 서버를 재시작하면 모두 로그아웃된다.
- 운영자 기능은 키 하나로 보호한다. 키가 인터넷을 지나가지 않도록 바깥에서는 부를 수 없게 막는다(contracts/api.md "운영자").

## Project Structure

### Documentation (this feature)

```text
specs/001-habit-bet/
├── plan.md              # 이 문서
├── research.md          # 기술 결정과 버린 대안
├── data-model.md        # 테이블과 계산 규칙
├── quickstart.md        # 실행 방법과 검증 시나리오
├── contracts/
│   └── api.md           # 프론트엔드와 백엔드의 API 약속
├── design.md            # Figma 주소와 화면별 노드 (디자인 직원이 만든다, 아직 없음)
├── checklists/
│   └── requirements.md  # 명세 품질 점검표
└── tasks.md             # /speckit-tasks가 만든다 (아직 없음)
```

### Source Code (repository root)

```text
backend/
├── build.gradle
├── Dockerfile
└── src/
    ├── main/java/com/jaksim/
    │   ├── config/          # 보안, 시계(Asia/Seoul), Swagger, 정산 스케줄
    │   ├── common/          # 오류 응답, 권한 검사
    │   ├── auth/            # 가입, 로그인, 로그아웃
    │   ├── group/           # 그룹, 구성원 자격, 초대 코드
    │   ├── certification/   # 사진 올리기·내려 주기, 반려
    │   ├── fine/            # reconcile, 자정 정산, 누적 벌금·상한
    │   ├── exemption/       # 면제 신청·승인·거절
    │   ├── board/           # 현황판·오늘 화면 조회, 순위
    │   ├── realtime/        # SSE 연결과 알림
    │   └── admin/           # 수동 정산, 시연 데이터
    ├── main/resources/application.yml
    └── test/java/com/jaksim/   # 벌금·상한·반려·면제·순위 규칙 테스트

frontend/
├── package.json
├── vite.config.ts           # 개발 중 /api를 백엔드로 넘긴다
└── src/
    ├── api/                 # API 호출, 타입, SSE 구독
    ├── pages/               # 로그인, 가입, 그룹 목록, 폰 화면, 현황판
    ├── components/          # 달력형 표, 순위, 벌금, 정산 내역, 사진 올리기
    └── lib/                 # 사진 줄이기(canvas), 날짜·금액 표시

deploy/
├── docker-compose.yml       # nginx + backend + mysql (로컬과 EC2 공용)
├── nginx.conf               # 정적 파일, /api 프록시, SSE 설정, 업로드 크기
├── frontend.Dockerfile      # React 빌드 결과를 nginx 이미지에 담는다
├── .env.example             # 필요한 환경 변수 이름 (값 없음)
└── README.md                # VPC·EC2 만들기, 배포, 발표 뒤 자원 삭제 절차
```

**Structure Decision**: 웹 애플리케이션 구조(backend + frontend)에 배포 파일을 모은 `deploy/`를 더했다.
백엔드는 기능별 패키지로 나눠, 사정 면제처럼 뒤 순위 기능을 통째로 빼기 쉽게 했다.

### 화면과 주소

| 주소 | 화면 | 대상 |
|---|---|---|
| `/login`, `/signup` | 로그인, 가입 | 폰·PC |
| `/groups` | 내 그룹 목록, 그룹 만들기, 초대 코드로 참여 | 폰·PC |
| `/g/:groupId` | 폰 화면: 오늘 목표, 사진 올리기, 친구들 사진, 반려 안내, 면제 신청, 방장에게만 보이는 면제 대기 목록(승인·거절) | 폰 |
| `/g/:groupId/board` | 현황판: 달력형 표, 순위, 벌금, 정산 내역 | PC |

반려는 사진을 보는 자리(폰 화면의 친구 사진, 현황판의 칸)에서 방장에게만 버튼을 보여 준다.

## 만드는 순서

명세의 우선순위를 따른다. 각 단계는 quickstart.md의 해당 시나리오가 통과해야 끝난 것으로 본다.

| 단계 | 내용 | 끝났다는 기준 |
|---|---|---|
| 0. 뼈대 | backend·frontend·deploy 프로젝트 생성, MySQL 연결, 오류 응답 형식, `open-in-view: false`, Swagger를 `/api/swagger-ui`에 연결, Docker Compose로 빈 화면 실행 | `docker compose up`으로 빈 앱과 Swagger 화면이 뜬다 |
| 1. US1 | 가입·로그인, 그룹 만들기, 초대 코드 참여, 그룹 목록 | quickstart 1~3 |
| 2. US2 | 사진 올리기(브라우저에서 줄이기), 오늘 화면, 사진 권한 | quickstart 4~5 |
| 3. US3 | 현황판 조회 API와 화면, 시연 데이터(인증 기록과 견본 사진까지. 벌금은 넣지 않는다) | quickstart 6~8 (벌금 칸은 0원) |
| 4. US4 | 그룹 행 잠금, reconcile, 자정 정산, 수동 정산, 규칙 테스트. 시연 데이터가 정산 함수로 벌금을 만들게 완성 | quickstart 9~10, `./gradlew test` |
| 5. US5 | SSE 알림(커밋 뒤 전송), 화면 다시 불러오기, 직접 재연결 | quickstart 11~12-2 |
| 6. US6 | 방장 반려, 반려 안내, 재업로드 | quickstart 13~14 |
| 7. US7 | 벌금 상한 표시와 테스트 (입력 칸은 1단계, 계산식은 4단계에서 이미 반영) | quickstart 15 |
| 8. US8 | 사정 면제 신청·승인·거절 | quickstart 16~17 |
| 9. 배포 | VPC, EC2, Docker Compose 배포, 실제 폰으로 확인, 삭제 절차 문서 | quickstart "배포 뒤 확인" |

- 3단계의 현황판은 벌금 표시 자리를 미리 만들고, 4단계에서 실제 값이 채워진다.
- 시간이 모자라면 8단계(사정 면제)를 통째로 뺀다. 이때 폰 화면의 면제 신청 버튼과 방장용 대기 목록 구역도 함께 뺀다.
- 인증 올리기(2단계)와 그룹 참여(1단계)는 처음부터 그룹 행을 잠그는 방식으로 만든다(data-model.md의 "잠금 규칙").
- 9단계는 2026-11-30까지 끝낸다. 요금이 나오는 자원을 만들기 전에 사장님께 알린다.

## 직원 분담 (구현 단계에서)

| 직원 | 맡을 일 |
|---|---|
| 백엔드 | `backend/` 전체와 규칙 테스트 |
| 프론트엔드 | `frontend/` 전체 |
| 디자인 | 폰 화면과 현황판의 화면 설계(Figma). 사장님이 유지하기로 정했다(2026-11-26). 사장님이 찾아 주는 참고 디자인을 받은 뒤 시작하며, 프론트엔드의 화면 작업은 이 설계를 따른다 |
| 설계 | 이 계획과 작업 목록의 검토 |
| 팀장 | 문서, `deploy/`, 직원 결과 확인과 보고 |

백엔드와 프론트엔드는 [contracts/api.md](./contracts/api.md)를 기준으로 나란히 작업한다.

## Complexity Tracking

위반 사항 없음.
