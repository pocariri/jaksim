# 작심내기

친구끼리 비공개 그룹을 만들어 매일 사진으로 습관을 인증하고, 빠진 날만큼 벌금이 자동으로 계산되는 웹 서비스다.
폰으로 인증하고 PC 현황판으로 다 같이 본다.

한성대학교 2026-2 클라우드 컴퓨팅 과제로 만들었다.

## 무엇을 해결하나

친구끼리 "운동 빠지면 천 원"을 걸면 보통 단톡방에 사진을 올리고 누군가 표로 세어 준다.
며칠 지나면 세는 사람이 지치고 내기는 흐지부지된다. 작심내기는 그 세는 일을 대신한다.

- 사진을 올리면 그날은 인증으로 기록된다.
- 자정이 지나면 인증하지 않은 사람에게 벌금이 붙는다.
- 누가 며칠 했고 얼마가 쌓였는지 현황판 한 화면에 보인다.
- 돈은 서비스가 받지 않는다. 금액만 계산하고 송금은 친구끼리 한다.

## 기능

| 기능 | 내용 |
|---|---|
| 가입과 그룹 | 아이디·비밀번호로 가입하고, 그룹을 만들어 초대 코드로 친구를 부른다 |
| 폰 사진 인증 | 폰에서 사진을 올리면 바로 인증된다. 사진은 브라우저에서 줄여서 보낸다 |
| PC 현황판 | 사람 × 날짜 표, 벌금 순위, 모인 기금, 정산 내역을 한 화면에 보여 준다 |
| 자동 벌금 | 매일 자정에 전날 인증하지 않은 사람에게 벌금을 붙인다. 여러 번 실행해도 결과가 같다 |
| 실시간 반영 | 누가 인증하면 열려 있는 현황판이 새로고침 없이 바뀐다 |
| 방장 반려 | 방장이 인증 사진을 반려하면 그 사람은 그날 안에 다시 올려야 한다 |
| 벌금 상한 | 한 사람의 누적 벌금이 그룹이 정한 상한에서 멈춘다 |
| 사정 면제 | 사정이 있는 날은 면제를 신청하고, 방장이 승인하면 벌금이 붙지 않는다 |

## 화면

### 폰에서 올리면 현황판이 바로 바뀐다

왼쪽은 방장이 PC로 보는 현황판, 오른쪽은 다른 구성원의 폰이다. 폰에서 사진을 올리면 현황판의 오늘 칸과
"오늘 인증" 숫자가 새로고침 없이 바뀐다.

![폰에서 인증 사진을 올리자 PC 현황판의 오늘 칸이 인증으로 바뀌는 모습](docs/screenshots/realtime.gif)

### 방장이 반려하면 폰에 바로 알려 준다

방장이 현황판에서 사진을 눌러 크게 보고 반려한다. 올린 사람의 폰에는 반려 안내와 "다시 올리기" 버튼이 바로 나타난다.

![방장이 인증을 반려하자 현황판의 칸이 반려로 바뀌고 폰에 다시 올리기 안내가 나타나는 모습](docs/screenshots/reject.gif)

### PC 현황판

사람 × 날짜 표, 오늘 인증한 사람, 모인 기금, 순위, 정산 내역을 한 화면에 보여 준다.

![PC 현황판 전체 화면](docs/screenshots/board.png)

### 폰 화면

| 로그인 | 오늘 인증 (올리기 전) | 오늘 인증 (올린 뒤) | 내 그룹 |
|---|---|---|---|
| <img src="docs/screenshots/phone-login.png" alt="폰 로그인 화면" width="200"> | <img src="docs/screenshots/phone-today-before.png" alt="폰 오늘 인증 화면, 사진을 올리기 전" width="200"> | <img src="docs/screenshots/phone-today-after.png" alt="폰 오늘 인증 화면, 사진을 올린 뒤" width="200"> | <img src="docs/screenshots/phone-groups.png" alt="폰 내 그룹 화면" width="200"> |

화면은 시연용 데이터로 찍었다. 인증 사진은 견본 그림이다.

## 구성

```text
브라우저 (폰, PC)
   │  HTTP
   ▼
┌──────────────── EC2 한 대 (Docker Compose) ────────────────┐
│                                                            │
│  nginx ── 정적 파일 (React 빌드 결과)                       │
│    │                                                       │
│    └─ /api ──▶ backend (Spring Boot) ──▶ mysql (MySQL 8.4) │
│                    │                                       │
│                    └─ 인증 사진 (Docker 볼륨)               │
└────────────────────────────────────────────────────────────┘
```

- **nginx**: React 화면을 내주고 `/api`를 백엔드로 넘긴다. 운영자 기능(`/api/admin`)은 바깥에서 부를 수 없게 막는다.
- **backend**: 계정, 그룹, 인증, 현황판, 벌금 정산, 실시간 알림(SSE)을 맡는다.
- **mysql**: 사용자, 그룹, 인증, 벌금, 면제 기록을 저장한다.
- AWS에서는 직접 만든 VPC의 공개 서브넷에 EC2 한 대를 두고 위 구성을 그대로 올린다.

### 기술

| 영역 | 사용한 것 |
|---|---|
| 백엔드 | Java 21, Spring Boot 4.2, Spring Security(세션), Spring Data JPA, MySQL 8.4 |
| 프론트엔드 | React 19, TypeScript, Vite, Tailwind CSS 4, React Router, TanStack Query |
| 실시간 | Server-Sent Events |
| 배포 | Docker Compose, Nginx, AWS EC2와 VPC |
| 문서 | Swagger(OpenAPI), Spec Kit |

### 설계에서 신경 쓴 점

- **벌금은 몇 번을 계산해도 같다.** 정산은 "그날 벌금이 있어야 하는가"를 다시 따져 기록을 맞추는 방식이라, 자정 예약 실행과 서버 재시작, 운영자 실행이 겹쳐도 벌금이 두 번 붙지 않는다.
- **그룹의 상태를 바꾸는 일은 그룹 행을 먼저 잠근다.** 자정 직전의 사진 올리기와 정산이 겹쳐도 순서가 정해진다.
- **알림은 저장된 뒤에 보낸다.** 화면이 알림을 받고 다시 불러올 때 옛 데이터를 받지 않는다.
- **사진은 그룹 구성원만 본다.** 반려된 사진은 올린 사람과 방장만 볼 수 있다.
- **백엔드는 테스트를 먼저 쓰고 구현했다.** 벌금, 상한, 반려, 면제 규칙을 자동 테스트로 확인한다.

## 실행

Docker와 Docker Compose가 필요하다.

```bash
cp deploy/.env.example deploy/.env    # 값을 채운다 (DB 비밀번호, 운영자 키, 시연 계정 비밀번호)
docker compose -f deploy/docker-compose.yml up -d --build
```

- 화면: http://localhost
- API 문서(Swagger): http://localhost/api/swagger-ui

시연용 그룹과 계정을 만들려면 서버 안에서 아래 명령을 실행한다. 가상 구성원 4명과 시연자 계정, 2주 치 기록이 생긴다.

```bash
curl -X POST http://localhost:8080/api/admin/demo-seed -H "X-Admin-Key: <deploy/.env의 ADMIN_KEY>"
```

만들어지는 계정은 아래와 같다. 비밀번호는 모두 `deploy/.env`의 `DEMO_PASSWORD` 값이다.

| 아이디 | 이름 | 역할 |
|---|---|---|
| `demo` | 시연자 | 일반 구성원 (오늘 인증을 직접 올려 볼 계정) |
| `demo1` | 지민 | 방장 (반려, 면제 승인) |
| `demo2`, `demo3`, `demo4` | 서연, 도윤, 하준 | 일반 구성원 |

### 개발할 때

```bash
docker compose -f deploy/docker-compose.yml up -d mysql   # DB만 띄운다
cd backend && ./gradlew bootRun                           # API: http://localhost:8080
cd frontend && npm install && npm run dev                 # 화면: http://localhost:5173
```

### 테스트

```bash
cd backend && ./gradlew test                      # 백엔드 자동 테스트
cd frontend && npm run build && npm run lint      # 타입 검사, 빌드, 코드 검사
```

## 폴더

```text
backend/    Spring Boot 프로젝트
frontend/   React 프로젝트
deploy/     Docker Compose, Nginx 설정, 배포 구성도
docs/       README에 넣은 화면 캡처
specs/      명세, 구현 계획, 데이터 모델, API 약속, 화면 설계, 작업 목록
```

문서는 [specs/001-habit-bet/](specs/001-habit-bet/)에 있다. 무엇을 만드는지는 `spec.md`, 어떻게 만드는지는 `plan.md`,
서버와 화면이 주고받는 약속은 `contracts/api.md`, 검증 방법은 `quickstart.md`에 적었다.

## 만들지 않은 것

실제 결제와 송금, 소셜 로그인, 푸시 알림, AI 사진 판별, 모르는 사람과 하는 공개 챌린지는 범위에서 뺐다.
