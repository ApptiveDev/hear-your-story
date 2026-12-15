# 들려줘요

## 소개

부모와 자녀가 매일 같은 질문에 답하며 서로의 이야기를 기록하는 Android 앱입니다.
부모는 목소리로, 자녀는 글로 답하고 두 사람이 모두 제출하면 서로의 답변을 확인합니다.

<a id="왜-만드는가"></a>

부모님의 긴 글 입력 부담을 줄이고, 평소 묻지 못했던 이야기를 원본 음성으로 남기는 것이
목적입니다. AI는 받아쓰기·글 정리·자녀 답변 낭독을 돕고, 기록의 기준은 원본 음성입니다.
APPTIVE 26-1 4팀 프로젝트이며 가입 대상은 만 14세 이상입니다.
가족 간 대화와 기록을 돕는 서비스로, 치료·건강 효과를 제공 기능으로 주장하지 않습니다.

[빠른 시작](#시작하기) · [주요 기능](#주요-기능) · [설정과 주의사항](#설정과-주의사항) ·
[아키텍처](#아키텍처) · [기술적 결정](#주요-기술적-결정) · [개발 문서](#저장소와-개발-문서) · [팀](#팀)

## 시작하기

먼저 저장소를 받습니다. 아래 명령은 macOS·Linux의 Bash/Zsh 기준입니다.

```bash
git clone https://github.com/ApptiveDev/hear-your-story.git
cd hear-your-story
```

### 1. 백엔드 없이 앱 화면 확인

Flutter **3.47.5**와 Android SDK, 실행할 Android 에뮬레이터 또는 USB 디버깅을 켠 실기기가
필요합니다. 처음 설치한다면 [Flutter 환경 설정](frontend/README.md#개발-환경)을 참고하세요.

```bash
flutter doctor
cd frontend
flutter pub get
flutter run
```

기본값은 `USE_MOCK=true`입니다. 저장소의 예시 데이터와 가짜 로그인으로 화면 흐름을
확인하므로 카카오·OpenAI·R2 키나 백엔드가 필요하지 않습니다. 실제 API·AI 연동을 검증하는
모드는 아닙니다. 녹음을 시험하려면 기기에서 마이크 권한을 허용하세요.

### 2. 로컬 백엔드 실행

별도 터미널에서 저장소 루트로 이동합니다. **JDK 17**, Docker와 Docker Compose가 필요합니다.
Gradle은 저장소의 Wrapper를 사용합니다.

```bash
cd backend
cp .env.example .env
```

`.env`의 `APP_JWT_SECRET`을 32바이트 이상의 임의 문자열로 바꾼 뒤 실행합니다.
기본 설정은 PostgreSQL 16, 로컬 파일 저장(`STORAGE_TYPE=local`), AI Mock 처리
(`AUDIO_PROCESSING_MODE=mock`)입니다.

```bash
docker compose up -d
set -a
source .env
set +a
./gradlew bootRun
```

서버가 시작되면 다른 터미널에서 확인합니다.

```bash
curl --fail http://localhost:8080/api/v1/health
```

정상 응답에는 `"status":"UP"`이 포함됩니다. DB를 포함한 준비 상태는
`http://localhost:8080/actuator/health/readiness`에서 확인할 수 있습니다.
Spring Boot는 `.env`를 자동으로 읽지 않으므로 위 환경변수 주입 과정이 필요합니다.

### 3. 앱을 실제 API에 연결

앱·서버에 같은 카카오 Native App Key를 설정하고, 카카오 콘솔에 Android 패키지명·서명 키
해시 등록과 OpenID Connect 설정을 완료해야 합니다. 서버 `.env`를 변경했다면 다시 주입하고
백엔드를 재시작합니다. [카카오 로그인 설정](frontend/README.md#카카오-로그인)을 참고하세요.

`frontend/`에서 다음 명령으로 실행합니다. `KAKAO_NATIVE_APP_KEY`에는 발급받은 값을 넣습니다.

```bash
flutter run --dart-define=USE_MOCK=false \
  --dart-define=KAKAO_FAKE_LOGIN=false \
  --dart-define=KAKAO_NATIVE_APP_KEY=YOUR_KAKAO_NATIVE_APP_KEY \
  --dart-define=API_BASE_URL=http://10.0.2.2:8080/api/v1
```

`10.0.2.2`는 Android 에뮬레이터에서 개발 PC에 접근하는 주소입니다. 실기기는 같은 네트워크의
개발 PC LAN IP로 바꾸고 방화벽을 확인하세요. 실제 서버에 연결해도 백엔드가 AI Mock 모드라면
음성 처리 결과는 Mock입니다. 실제 OpenAI·R2 연결은 아래 설정을 따릅니다.

## 주요 기능

| 사용자에게 제공하는 결과 | 동작 |
|---|---|
| 가족끼리 연결된 대화 공간 | 카카오 로그인과 초대 코드로 부모·자녀를 1:1로 연결 |
| 같은 질문에 서로 다른 방식으로 답변 | 부모는 녹음, 자녀는 글로 답하고 모두 제출하면 서로의 답변 공개 |
| 부모님의 목소리와 읽을 수 있는 기록 | 원본 음성 보관, STT 받아쓰기와 LLM 정리 텍스트 제공 |
| 자녀의 글을 들을 수 있는 답변 | TTS로 자녀의 텍스트 답변을 음성으로 제공 |
| 다시 찾아볼 수 있는 가족 기록 | 공개된 지난 이야기 조회와 월별 조회 API 지원 |
| 본인이 관리하는 기록과 계정 | 본인 답변 삭제, 이름 변경, 회원 탈퇴 API 지원 |

월별 조회·회원 탈퇴의 실서버 앱 메뉴는 빌드 설정과 연동 확인이 필요합니다.
사진 첨부는 [API 계약의 미구현 초안](docs/api-contract.md#11-출시-준비-기능--개발-초안)이며,
정해진 시각의 질문 푸시 알림은 현재 구현 범위에 포함하지 않습니다.

## 설정과 주의사항

| 대상 | 설정 위치·주요 값 | 상세 안내 |
|---|---|---|
| 백엔드 | `backend/.env.example` → `.env`: DB 연결, `APP_JWT_SECRET`, 카카오 키 | [백엔드 설정](backend/README.md#환경변수) |
| 실제 음성 처리 | `AUDIO_PROCESSING_MODE=openai`, `OPENAI_API_KEY` | [음성 처리 활성화](backend/README.md#실제-음성-처리-활성화) |
| 비공개 음성 저장소 | `STORAGE_TYPE=r2`, `R2_*` 자격증명·버킷 | [백엔드 설정](backend/README.md#환경변수) |
| Flutter 실제 빌드 | `--dart-define` 또는 `config/staging.example.json`을 복사한 로컬 설정 | [출시 빌드 안내](frontend/RELEASE.md) |
| 장애 알림 수신기 | 별도 서비스의 `SENTRY_CLIENT_SECRET`, `DISCORD_WEBHOOK_URL`, SQLite 경로 | [수신기 실행·배포](alert-receiver/README.md) |

- `.env`, 서버 비밀키와 서명 정보는 커밋하거나 Flutter 빌드 설정에 넣지 않습니다.
- 로컬 백엔드와 PostgreSQL은 기본 8080·5432 포트를 사용합니다. 포트가 충돌하면
  [백엔드 실행 안내](backend/README.md)를 확인하세요. 기존 DB나 Volume을 삭제하지 않습니다.
- Android의 로컬 HTTP 통신은 debug 빌드에서 허용합니다. 실제 배포 환경은 HTTPS를 사용합니다.
- Windows의 환경변수 주입은 [백엔드 IntelliJ 설정](backend/README.md)과
  [PowerShell 빌드 안내](frontend/RELEASE.md)를 참고하세요. Bash의 `source` 명령을 그대로 쓰지 않습니다.
- 수신기는 앱 실행에 필수가 아닙니다. 운영 시 SQLite 보존용 Volume과 단일 replica·worker를
  사용합니다. 현재는 알림 전달 서비스이며 LLM 진단·자동 재시작·롤백은 구현하지 않았습니다.

## 아키텍처

```mermaid
flowchart LR
  App[Flutter Android 앱] --> API[Spring Boot API]
  API --> DB[(PostgreSQL)]
  API --> R2[(비공개 Cloudflare R2)]
  API --> Worker[비동기 STT · LLM · TTS]
  Worker --> AI[OpenAI]
  Worker --> DB
  Worker --> R2
  API -. 기술 장애 .-> Sentry
  Worker -. 기술 장애 .-> Sentry
  Sentry --> Receiver[Python 알림 수신기]
  Receiver --> Outbox[(SQLite outbox)]
  Outbox --> Discord[Discord 웹훅]
```

| 영역 | 사용 기술 |
|---|---|
| 앱 | Flutter 3.47.5 · Dart 3.13.4 · Riverpod · go_router · Dio · record · just_audio |
| 서버 | Java 17 · Spring Boot 3.5.16 · Spring Security · JPA · Flyway · Actuator |
| 데이터·외부 연동 | PostgreSQL 16 · Cloudflare R2 · Kakao OIDC · OpenAI STT/LLM/TTS |
| 배포·운영 | Railway · GitHub Actions · Sentry · Python/Gunicorn · SQLite · Discord |

## 주요 기술적 결정

| 결정 | 해결하려는 문제와 구현 |
|---|---|
| 업로드와 AI 처리 분리 | 녹음을 저장한 뒤 접수 응답을 반환하고 STT·LLM은 비동기로 실행. AI 실패 시에도 원본 음성 보존 |
| 배포 중 작업 종료·복구 | readiness로 배포 준비 상태를 확인하고, 실행 중 작업 종료 대기와 오래된 미완료 작업 복구 구현. 처리 버전으로 이전 작업의 늦은 결과 차단 |
| 업무 거절과 기술 장애 분리 | `BusinessException`·인증·입력·저장소 예외를 구분하고 공통 응답 형식 유지. 기술 장애는 안전한 원인 정보와 `traceId`로 추적 |
| 장애 알림 전달 분리 | Sentry 서명 검증 후 SQLite outbox에 저장하고 Discord 전송. 이벤트 중복 억제·재시도·웹훅 단위 429 대기 구현 |

배포·복구의 조건과 검증 범위는 [백엔드 운영 안내](backend/README.md#railway-배포-준비-상태),
알림 전달 방식은 [수신기 문서](alert-receiver/README.md)를 참고하세요.

## 저장소와 개발 문서

문서는 [읽는 순서와 상태 안내](docs/README.md), 기술적 판단은
[주요 기술적 결정](docs/engineering-decisions.md)에서 확인할 수 있습니다.

```text
frontend/        Flutter 앱, Mock 데이터, Android 빌드 스크립트
backend/         Spring Boot API, DB 마이그레이션, 테스트
alert-receiver/  Sentry → Discord 알림 전달 서비스
support-site/    개인정보 처리방침·지원 페이지 생성 도구
docs/            API 계약, QA, 운영 절차, 경쟁 서비스 분석
```

- [API 계약](docs/api-contract.md): 요청·응답·상태값의 기준. 확정 기능과 초안 구분
- [프론트엔드 개발](frontend/README.md) / [백엔드 개발](backend/README.md): 환경 설정·실행·트러블슈팅
- [출시 빌드](frontend/RELEASE.md) / [통합 QA](docs/release-qa.md): 설치 파일 생성과 실기기 검증
- [웹 계정 삭제 운영](docs/account-deletion-operations.md) / [지원 페이지](support-site/README.md)
- [경쟁 서비스 분석](docs/competitor-analysis.md): 유사 서비스 비교와 기획 참고 자료
- [협업 규칙](AGENTS.md): 작업 전 확인. 기능별 브랜치와 작은 PR로 변경 관리

CI와 같은 기본 검증 명령입니다. 각 디렉터리에서 실행합니다.

```bash
# frontend/
dart format --output=none --set-exit-if-changed .
flutter analyze
flutter test

# backend/
./gradlew check --no-daemon

# alert-receiver/ (의존성 설치 후)
python3 -m unittest discover -s tests -v
```

## 팀

| 역할 | 이름 | 담당 |
|---|---|---|
| PO·기획 | 윤서현 | 기획, 질문 세트, 정책 |
| 디자인 | 장은우 | UI 디자인 |
| 백엔드 | 제수지 | 인증·가족 연결·질문 배정, 서버 구조·운영 |
| 프론트엔드 | 박강현 | 가입·가족 연결·오늘 홈 |
| 프론트엔드 | Yin Min Aye (인민에이) | 부모 녹음·재생, 자녀 답변 듣기 |
| 프론트엔드 | 정우영 | 공통 기반, 자녀 답변·지난 이야기 |
