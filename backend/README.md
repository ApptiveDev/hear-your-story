# Backend — 가족 질문·음성 기록 서비스

Spring Boot 백엔드다. 구현 규칙은 [`AGENTS.md`](AGENTS.md), 요청·응답 계약은
[`../docs/api-contract.md`](../docs/api-contract.md)를 참고한다.

## 요구 사항

- JDK 17
- Docker / Docker Compose
- Gradle은 저장소의 Wrapper 사용

버전 확인:

```bash
java -version
./gradlew --version
docker compose version
```

## 로컬 실행

```bash
cp .env.example .env
docker compose up -d
set -a
source .env
set +a
./gradlew bootRun
```

Spring Boot는 `.env`를 자동으로 읽지 않는다. IntelliJ로 실행한다면 `.env`의
값을 Run Configuration의 Environment variables에 넣는다.

서버 기본 주소는 `http://localhost:8080`, Android 에뮬레이터에서 접근할 때는
`http://10.0.2.2:8080`이다.

## 환경변수

| 변수 | 설명 |
|---|---|
| `DB_URL`, `DB_USERNAME`, `DB_PASSWORD` | PostgreSQL 연결 정보 |
| `APP_JWT_SECRET` | HS256 서명 키, 32바이트 이상 |
| `APP_ACCESS_TOKEN_EXPIRATION_MINUTES` | 서비스 access token 만료 시간, 기본 30분 |
| `APP_REGISTRATION_TOKEN_EXPIRATION_MINUTES` | 카카오 신규 가입용 token 만료 시간, 기본 10분 |
| `APP_REFRESH_TOKEN_EXPIRATION_DAYS` | refresh token 만료 시간, 기본 30일 |
| `KAKAO_NATIVE_APP_KEY` | 카카오 ID token의 `aud` 검증에 사용할 Native App Key |
| `KAKAO_ADMIN_KEY` | 회원 탈퇴 시 카카오 연결 해제에 사용할 Admin Key |
| `WEB_DELETION_ENABLED` | 앱 밖 카카오 본인 확인·탈퇴 HTML 경로 활성화, 기본 `false` |
| `KAKAO_REST_API_KEY`, `KAKAO_CLIENT_SECRET` | 앱과 같은 카카오 앱의 웹 로그인용 서버 자격증명 |
| `WEB_DELETION_REDIRECT_URI` | 콘솔에 등록한 고정 HTTPS `/login/oauth2/code/kakao-deletion` 콜백 |
| `OPENAI_API_KEY` | STT·LLM·TTS 호출 키 |
| `R2_ACCOUNT_ID` | Cloudflare 계정 ID |
| `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY` | R2 S3 호환 자격증명 |
| `R2_BUCKET_NAME` | 비공개 원본 음성 bucket |
| `R2_JURISDICTION` | 버킷 생성 시 선택한 관할: `default`(기본), `us`, `eu`, `fedramp` |
| `STORAGE_TYPE` | `local`(기본) 또는 `r2` |
| `AUDIO_PROCESSING_MODE` | `mock`(기본) 또는 `openai` |
| `PROCESSING_RECOVERY_*` | 중단된 STT/TTS 작업의 복구 활성화·지연·주기·배치 크기 |
| `ACCOUNT_DELETION_*` | 저장 파일·카카오 연결 해제 작업의 최초 실행 지연·재시도 주기 |
| `PUSH_NOTIFICATION_ENABLED` | Firebase 푸시 계획·발송 활성화, 기본 `false` |
| `FIREBASE_SERVICE_ACCOUNT_BASE64` | 같은 Firebase 프로젝트의 서버 서비스 계정 JSON을 Base64로 인코딩한 비밀값 |
| `OPENAI_TRANSCRIPTION_MODEL`, `OPENAI_SUMMARY_MODEL` | STT·이야기 정리 모델 |
| `OPENAI_TTS_MODEL`, `OPENAI_TTS_VOICE` | 자녀 답변 음성 합성 모델·목소리 |
| `JPA_SHOW_SQL` | 로컬 SQL 출력 여부, 기본 `false` |
| `JPA_DDL_AUTO` | 기본 `validate`; Flyway 적용 결과와 Entity 매핑이 같은지 검사 |

푸시 알림은 V9(설정·토큰), V10(발송 대기열) Flyway migration을 사용한다.
기존 사용자·답변을 지우거나 운영 DB에서 수동으로 테이블을 만들 필요가 없다.
발송 설정과 활성화·QA 순서는 [푸시 알림 운영 안내](../docs/push-notification-operations.md)를 따른다.

실제 `.env`, API key, 비밀번호는 커밋하지 않는다. 전체 형식은
[`.env.example`](.env.example)을 복사해 사용한다.

웹 삭제의 콘솔 설정·환경변수·단일 replica 제한·실환경 QA는
[`웹 계정 삭제 운영 절차`](../docs/account-deletion-operations.md)를 따른다.
설정을 준비한 뒤 기능을 켠다. 기존 모바일 API의 Bearer 인증과 웹 세션은 분리된다.

### 데이터베이스 마이그레이션

애플리케이션 시작 시 Flyway가 `src/main/resources/db/migration`의 SQL을 버전 순서대로
적용하고 Hibernate는 결과 스키마를 검증만 한다. 테이블이나 컬럼을 변경할 때는 이미
적용된 파일을 수정하지 말고 다음 버전의 `V{번호}__설명.sql`을 추가한다.

### Railway 배포 준비 상태

Actuator의 `readinessState`와 `db`로 새 배포가 요청을 받을 준비가 되었는지 확인한다.
의존성은 `spring-boot-starter-actuator`, 설정은 `application.yaml`의 `management`에 있다.
응답·인증 계약은 [API 계약 5.0](../docs/api-contract.md#50-서버-상태--get-health)을 따른다.
기존 `/api/v1/health`는 유지하며 readiness와 달리 DB 연결을 검사하지 않는다.

적용 순서:

1. CI·사람 리뷰와 API Issue #122의 담당자 확인 후 코드를 배포한다.
   첫 배포는 기존 Railway Healthcheck Path(`/api/v1/health`)로 진행한다.
2. 배포된 주소에서 `GET /actuator/health/readiness`의 준비 완료 응답을 확인한다.
3. Railway 백엔드 서비스의 Settings → Deploy → Healthcheck Path를
   `/actuator/health/readiness`로 변경하고 설정을 적용한다. Timeout은 우선 기존 300초를 유지한다.
4. 다음 배포에서 readiness 성공 후 새 버전으로 트래픽이 전환되는지 확인한다.
   새 코드가 배포되기 전에 경로부터 변경하지 않는다.

readiness는 애플리케이션과 동일한 `PORT`를 사용한다. 토큰이 필요하지 않으며 다른
Actuator 경로는 일반 앱 사용자도 접근할 수 없다. health 외 endpoint는 활성화하지 않고
상세 정보와 endpoint 탐색 링크도 노출하지 않는다. OpenAI·R2를 readiness에서 호출하지 않는다.
DB 장애 시 readiness는 실패하지만, DB를 재시작하거나 복구하는 기능은 아니다.

Railway Healthcheck는 배포 전환용이며 배포 이후의 지속적인 장애 감시를 대신하지 않는다.
이번 설정만으로 무중단 배포 전체가 검증된 것은 아니다. 아래 종료 대기와 별개로
DB 변경 호환성, 실제 Railway 배포 중 연속 요청·음성 작업은 staging에서 확인한다.
백엔드 서비스 자체에 Volume이 있으면 Railway의 배포 중단 제한을 확인해야 한다.

참고: [Railway Healthchecks](https://docs.railway.com/deployments/healthchecks),
[Spring Boot readiness](https://docs.spring.io/spring-boot/3.5/reference/actuator/endpoints.html#actuator.endpoints.kubernetes-probes).

### 배포 중 비동기 음성 작업 종료·복구

`AsyncConfig`의 `recordingTaskExecutor`는 종료 시 실행 중 작업을 즉시 interrupt하지 않고
큐에 들어온 작업도 처리하며 최대 20초 기다린다. `entityManagerFactory`에 대한 명시적
의존성과 `RecordingStorage` 주입을 두어 이 대기 중에는 JPA·DB 연결과 R2 클라이언트가
먼저 종료되지 않도록 한다.
Spring이 executor를 초기화하므로 `@Bean` 메서드에서 수동으로 초기화하지 않는다.

Railway 백엔드 서비스의 초기 운영 설정은 다음과 같다.

| 변수 | 값 | 목적 |
|---|---|---|
| `RAILWAY_DEPLOYMENT_OVERLAP_SECONDS` | `10` | 새 배포 활성화 후 이전 배포 유지 |
| `RAILWAY_DEPLOYMENT_DRAINING_SECONDS` | `60` | SIGTERM 이후 강제 종료까지 최대 대기 |
| `SPRING_LIFECYCLE_TIMEOUT_PER_SHUTDOWN_PHASE` | `30s` | 웹 요청 등 Spring 종료 단계별 최대 대기 |

웹 요청 종료 대기 30초와 음성 executor 대기 20초를 기준으로 60초 안에 여유를 둔
초기값이다. Spring의 시간은 **단계별** 제한이므로 전체 프로세스 종료가 50초 내에
완료된다고 보장하지 않는다. 다른 종료 단계가 추가되면 실제 종료 시간을 재측정한다.
executor의 20초는 작업마다가 아니라 전체 큐와 실행 중 작업에 대한 합산 대기 시간이다.
20초가 지나면 Spring은 나머지 종료 절차를 진행하며, executor가 작업 완료를 보장하거나
미완료 작업을 강제로 중단하는 것은 아니다. Railway는 Draining 한도에서 강제 종료할 수 있다.

프로세스 종료로 DB에 미완료 상태가 남으면 기존 `AsyncProcessingRecoveryScheduler`가
마지막 상태 갱신으로부터 기본 5분 지난 작업을 기본 1분 주기로 찾아 다시 실행한다.
복구는 처리 버전을 교체하므로 이전 버전의 늦은 결과·실패가 새 작업을 덮어쓰지 못한다.
정상 완료 또는 이미 `FAILED`인 작업은 자동 재처리하지 않는다. 운영에서는
`PROCESSING_RECOVERY_ENABLED=true`(기본값)가 유지되는지 확인한다.

자동 검증은 컨텍스트 종료 시 실행·대기 작업 완료와 자원 종료 순서, 대기 시간 상한,
DB 미완료 작업 복구·이전 처리 버전 차단을 확인한다. 외부 OpenAI 호출 자체는 중복될 수
있으므로 외부 비용까지 exactly-once를 보장하지 않는다. 실제 SIGKILL·네트워크 지연은
staging에서 음성 처리 중 재배포해 확인한다. 먼저 중단된 작업이 미완료 상태로 남는지,
기본 5분 유예 이후 복구되어 완료되는지와 새 결과가 유지되는지 확인한다.

### 실제 음성 처리 활성화

기본 설정은 로컬 파일 저장과 Mock STT·LLM을 사용한다. R2와 OpenAI를 실제로
사용하려면 `.env`에서 다음 값을 설정한다.

```dotenv
STORAGE_TYPE=r2
AUDIO_PROCESSING_MODE=openai
OPENAI_API_KEY=...
R2_ACCOUNT_ID=...
R2_ACCESS_KEY_ID=...
R2_SECRET_ACCESS_KEY=...
R2_BUCKET_NAME=...
R2_JURISDICTION=default
```

R2 bucket은 비공개로 유지한다. 앱에는 원본 object key 대신 15분 동안 유효한
GET Signed URL만 반환한다. 실제 모드에서도 업로드 API와 폴링 상태 계약은 Mock과
동일하다.

### 미국 관할 운영 R2 버킷 연결

1. Cloudflare R2에서 새 버킷을 만들 때 **Specify jurisdiction → United States**를 선택한다.
   Location Hint의 북미 선택과는 다르며 기존 버킷의 관할은 변경할 수 없다.
2. 새 버킷에 한정된 Object Read & Write 자격증명을 생성한다. 키는 저장소·채팅에 공개하지 않는다.
3. 이 설정을 지원하는 백엔드 배포에 맞춰 Railway **운영 백엔드 서비스**에
   `R2_JURISDICTION=us`, `R2_BUCKET_NAME`, `R2_ACCESS_KEY_ID`, `R2_SECRET_ACCESS_KEY`를 함께 설정한다.
   `R2_ACCOUNT_ID`는 같은 Cloudflare 계정이면 유지한다. 스테이징 설정은 별도로 유지한다.
4. 재배포 후 운영 앱으로 녹음 저장·재생, 자녀 답변 음성 재생, 본인 답변 삭제 또는 테스트 계정 탈퇴를 확인한다.
   DB 전체 초기화나 질문 삭제는 필요하지 않다.

`us`를 선택하면 업로드·읽기·삭제 클라이언트와 재생 URL 서명기가 모두
`https://<ACCOUNT_ID>.us.r2.cloudflarestorage.com`을 사용한다. AWS SDK의 region은 `auto`로 유지한다.
설정이 없으면 기존 기본 주소를 사용하며, 지원하지 않는 관할 값은 시작 시 검증 오류로 거절한다.

버킷·관할 설정 변경은 기존 파일을 자동으로 옮기지 않는다. DB가 파일의 object key만 보관하므로
기존 운영 파일이 있다면 전환 전에 같은 object key로 이전하고, 삭제 대기 작업과 이전 버킷에 남는 사본도
확인·정리해야 한다. 기존 파일이 참조되는 동안 이전 버킷을 삭제하지 않는다.
비공개 설정을 유지하며 `r2.dev`·공개 도메인을 활성화하지 않는다.

객체 저장 관할과 요청 처리·로그 전체의 위치는 구분한다.
공식 [R2 데이터 위치](https://developers.cloudflare.com/r2/reference/data-location/)와
[인증 안내](https://developers.cloudflare.com/r2/api/tokens/)를 참고한다.

## 테스트

### 녹음 정리의 원문 보존

한 문장 이하의 받아쓰기 결과는 LLM에 보내지 않고 그대로 반환한다. 여러 문장은 Responses API의
구조화 출력으로 원문 문장 번호만 선택하게 하고, 서버가 해당 문장을 원래 순서대로 연결한다.
모델이 작성한 새 이야기·단어는 정리 글에 넣지 않는다. 범위 밖·중복·역순 번호나 잘못된 형식,
미완성 응답이면 받아쓰기 원문을 보존한다. 빈 응답·통신 오류는 기존 LLM 실패 처리로 전달한다.

정리 단계에서 내용 추가를 차단하는 것이며 STT의 받아쓰기 정확성을 보장하는 기능은 아니다.
운영 검증 시 원본 음성·`stt_text`·`summary_text`를 대조하되 원문을 로그에 남기지 않는다.
변경은 새로 처리하는 녹음부터 적용되고 이미 저장된 정리 글은 자동으로 수정하지 않는다.

공식 [Structured Outputs](https://developers.openai.com/api/docs/guides/structured-outputs) 지원 모델을
사용해야 하며 기본 정리 모델인 `gpt-4o-mini`는 이 형식을 지원한다. 응답 저장은 `store=false`를 유지한다.

### 검사 실행

```bash
./gradlew test
```

## 포맷·린트 자동화

Java 코드 형식은 Spotless의 Eclipse formatter로 통일한다. 탭 너비는 4,
줄 길이 기준은 120자이며 설정은 `config/formatter/eclipse.xml`에서 관리한다.
Checkstyle은 wildcard·중복·미사용 import, 타입·메서드 이름, 빈 문장,
equals/hashCode 쌍을 검사한다. **들여쓰기·공백·줄바꿈·import 순서는 Spotless만
담당**하므로 Checkstyle에 중복 스타일 규칙을 추가하지 않는다.

```bash
./gradlew spotlessApply                 # Java 형식 자동 수정
./gradlew spotlessCheck                 # 형식 검사 (수정하지 않음)
./gradlew checkstyleMain checkstyleTest  # main/test 린트 검사
./gradlew check --no-daemon              # 포맷·린트·전체 테스트 (CI와 동일)
```

IntelliJ에서는 backend의 `.editorconfig`를 적용하고, 최종 형식은 Gradle 창의
`spotlessApply`로 맞춘다. IDE 자체 포맷터와 Gradle 포맷 결과가 다르면 Gradle
결과를 기준으로 한다. 도구 버전은 `build.gradle`에 고정한다.
린트 보고서는 `build/reports/checkstyle/`에서 확인한다.

## API 개발 순서

1. `GET /api/v1/health`
2. 가입·JWT, 페어링
3. 오늘 질문·Assignment
4. 자녀 답변·공개 상태
5. 녹음 업로드·폴링(Mock 처리)
6. R2·STT·LLM 실제 연동
7. TTS·지난 이야기

## Mock 질문 교체

MVP 날짜별 질문은 `src/main/resources/seed/mock-questions.json`에서 관리한다.
회의 후 질문이 확정되면 기존 `id`와 `scheduledDate`를 유지한 채 `text`,
`category`를 수정한다. 질문 안내 TTS가 준비되기 전까지 `audioUrl`은 `null`이며,
서버 재시작 시 JSON 내용이 DB에 반영된다.

프론트는 [`../docs/api-contract.md`](../docs/api-contract.md)의 JSON으로 먼저
개발한다. 백엔드가 완성될 때까지 기다릴 필요가 없다.

## 자주 겪는 문제

| 증상 | 확인할 것 |
|---|---|
| DB 연결 실패 | `docker compose ps`, `.env`의 DB 값, 5432 포트 충돌 |
| `password authentication failed for user "postgres"` | 5432를 다른 PostgreSQL이 쓰는지 `docker ps`로 확인하고, 해당 DB의 비밀번호와 `DB_PASSWORD`를 맞춘다. 기존 볼륨은 컨테이너 환경변수만 바꿔도 비밀번호가 바뀌지 않는다. |
| 환경변수가 비어 있음 | `.env`를 셸에 export했는지 또는 IDE에 등록했는지 확인 |
| Android에서 접속 실패 | 에뮬레이터는 `localhost` 대신 `10.0.2.2` 사용 |
| `401 Unauthorized` | Bearer token 만료·누락 및 Security 공개 경로 확인 |
| OpenAI `401` | API key 유효성·실제 실행 설정의 키 주입 확인 |
| OpenAI `429` | `providerCode`로 잔액·할당량 부족과 요청 속도 제한 구분 |

### 기존 PostgreSQL이 5432를 사용 중일 때

`docker compose ps`에는 아무것도 없는데 `docker ps`의 다른 컨테이너가 5432를
사용한다면 다음 중 하나만 선택한다.

1. 기존 DB를 계속 사용: 기존 DB 비밀번호를 `.env`의 `DB_PASSWORD`와 IntelliJ
   Run Configuration에 넣는다.
2. 이 프로젝트 DB를 사용: 기존 컨테이너를 먼저 중지하고 `docker compose up -d`를
   실행한다. 기존 컨테이너 삭제나 volume 삭제는 하지 않는다.

IntelliJ는 프로젝트의 `.env`를 자동으로 읽지 않는다. `.env`를 만들었더라도 Run
Configuration의 Environment variables에 넣지 않았다면 기본값으로 접속한다.

## 외부 연동 오류 로그 읽기

사용자에게 보낼 API 오류와 서버에서 원인을 진단할 정보를 분리한다.
API 요청·응답 계약은 변경하지 않는다.

예외는 공통 부모 대신 발생 원인에 따라 구분하며 모두 `RuntimeException`을 직접 상속한다.

| 예외 | 책임 |
|---|---|
| `BusinessException` | 업무 상태·역할·소유권·리소스 조건에 따른 거절 |
| `AuthenticationFailureException` | 사용자 신원·토큰 검증 실패 |
| `RequestValidationException` | 직접 서비스 호출을 포함한 요청값·파일 검증 실패 |
| `StorageException` | 저장소 기술 장애. 원본 원인은 `DependencyException`으로 연결 |
| `AudioProcessingException` | STT·LLM·TTS 실패 단계와 실패 코드 |

앞의 세 예외는 HTTP 처리기가 기존 `ApiErrorFactory`로 공통 응답을 만든다.
Spring Security 필터의 인증·인가 실패는 기존 entry point와 access denied handler가 처리한다.
탈퇴 웹페이지는 같은 예외를 HTML로 변환하며, 백그라운드 작업은 처리기가 실패 상태를 저장한다.
`StorageException`과 예상하지 못한 서버 오류, 백그라운드 처리 실패는 기존 `FailureLogger`를 통해
안전한 로그와 Sentry 이벤트를 남긴다. 일반적인 사용자 요청 거절은 장애로 보고하지 않는다.

```text
R2 / 로컬 파일 / OpenAI 원본 오류
  → DependencyException: 공급자·작업·상태·허용된 오류 코드·원인 분류 + 원본 cause
  → 저장소는 StorageException, 음성 처리는 AudioProcessingException
  → HTTP 공통 처리기 / STT·LLM·TTS 작업 처리기에서 FailureLogger 호출
  → 안전한 로그 + 기존 API 응답 또는 DB 처리 실패 상태
```

예를 들어 아래 로그라면 서버의 사용자 인증이 아닌 OpenAI STT 인증 실패다.
`httpStatus`는 외부 서비스의 응답 상태이며, 앱으로 반환하는 HTTP 상태와 다르다.

```text
Operation failed: traceId=..., stage=STT, failureCode=OPENAI_STT_FAILED, provider=OPENAI, operation=STT, httpStatus=401, providerCode=invalid_api_key, reason=AUTHENTICATION_FAILED, causeType=Unauthorized, location=...
```

| 필드 | 읽는 방법 |
|---|---|
| `traceId` | 응답의 `X-Trace-Id`·JSON `traceId`와 연결. HTTP 요청에서 시작한 비동기 작업에도 전달 |
| `stage` / `operation` | 처리 단계와 실제 실패 작업. R2 읽기·쓰기·삭제·URL 서명을 구분 |
| `provider` | `R2`, `LOCAL`, `OPENAI` |
| `httpStatus` | 외부 HTTP 응답. `0`은 응답 상태가 없음(파일·네트워크·클라이언트 오류 등) |
| `providerCode` | 허용 목록의 공급자 코드만 기록. 미확인 코드·비JSON 응답은 `unknown` |
| `reason` | 인증, 권한, 리소스 없음, 할당량 부족, 속도 제한, timeout·DNS·TLS·파일 권한 등 |
| `causeType` / `location` | 원인 예외 종류와 우리 코드의 예외 발생 위치 |

`insufficient_quota`는 `QUOTA_EXHAUSTED`, `rate_limit_exceeded`는 `RATE_LIMITED`로 분류한다.
429인데 공급자 코드가 없으면 추측하지 않고 `THROTTLED_OR_QUOTA`로 기록한다.
처리 경계에서 로그를 남기고 어댑터에서는 예외만 변환하여 중복 기록을 줄인다.
정기 삭제 등 요청 밖에서 시작한 작업에는 로그용 추적 ID를 새로 생성한다.

원본 예외는 cause로 보존하지만 `exception.getMessage()`·HTTP 본문·헤더·URL·음성
object key·답변 원문·Throwable 전체를 로그에 출력하지 않는다. 일반적인 4xx 업무
오류는 서버 장애 ERROR 로그로 기록하지 않는다. `UNCLASSIFIED` 등으로 남는 알 수
없는 오류는 위치·예외 종류로 추가 조사한다. 모든 공급자 오류를 단정할 수는 없다.


## 역할별·순차 질문 배포

기존 날짜별 질문과 답변은 보존한다. `QUESTION_SEQUENCE_ENABLED` 기본값은 `false`이며,
`true`일 때 새 Assignment만 페어링일 기준 회차로 선택한다. 상세 정책은
[API 계약](../docs/api-contract.md#54-오늘-상태--get-today), 실행 순서는
[질문 전환 안내](../docs/question-sequence-rollout.md)를 따른다.

출시용 100개 질문은 `scripts/seed-launch-questions.sql`에서 명시적으로 등록한다.
자동 초기화 seed와 달리 서버 재시작 시 실행하지 않는다. 같은 회차가 이미 있으면
덮어쓰지 않고 문구가 다른 경우 트랜잭션을 취소한다. 기본 문구는 부모·공통,
`child_text`는 자녀용이며 공통 질문에서는 `NULL`이다.


## 앱 카카오 로그인 nonce

`POST /api/v1/auth/kakao/challenges` → 앱 Kakao SDK에 nonce 전달 →
`POST /api/v1/auth/kakao`의 idToken + challengeId 전송 순서다.
Flyway V8은 nonce 해시와 5분 만료 시간을 보관하는 `login_challenges` 테이블을 추가한다.
별도 Redis·비밀키·새 환경변수는 필요하지 않다. nonce와 ID token은 로그에 남기지 않는다.
서명 검증 완료 후 DB 조건부 삭제가 1건인 요청만 성공하므로 다중 서버에서도 재사용을 차단한다.
만료 데이터는 매분 정리한다. 운영 공개 API의 트래픽 제한은 별도 게이트웨이 운영 항목이다.

구버전 앱의 challenge 없는 로그인은 실패하므로 아래 안내 순서로 동시 배포해야 한다.
[로그인 보안 보강 배포 안내](../docs/mobile-login-nonce-rollout.md)

## Sentry 오류 추적

Sentry Java SDK로 기존 FailureLogger에서 처리하는 HTTP 5xx, R2·STT·TTS 처리 실패,
파일 삭제 재시도 실패, 회원 탈퇴 후 삭제·카카오 연결 해제 실패와 백그라운드 배치 실패를
수집한다. DSN이 비어 있으면 전송하지 않는다.
자동 요청·로그 수집 대신 기존 처리 경계에서 한 번씩 전송한다.

| 환경변수 | 설정 |
|---|---|
| SENTRY_DSN | 해당 Sentry 프로젝트 DSN. Railway 환경변수에만 저장 |
| SENTRY_ENVIRONMENT | staging 또는 production. 기본 local |
| SENTRY_RELEASE | 배포 식별자. 미설정 시 RAILWAY_GIT_COMMIT_SHA, 없으면 unknown |
| SENTRY_TEST_EVENT_ENABLED | 기본 false. staging에서 true인 경우 서버 준비 완료 시 테스트 오류 1건 전송 |

개인정보 추가 수집은 코드에서 항상 false로 고정한다. 기존에 추가한
SENTRY_SEND_DEFAULT_PII 변수는 필요하지 않다.
전송 항목은 예외 클래스, 애플리케이션 파일·함수·줄 번호, stage, failureCode, traceId,
환경과 배포 식별자 및 아래 원인 태그다. 예외 메시지·cause 원문, 사용자, HTTP 요청,
breadcrumb, extra는 전송 전에 제거한다.

| 태그 | 의미 | 예시 |
|---|---|---|
| `provider` | 실패한 외부 연동 또는 저장소 종류 | `OPENAI`, `R2`, `LOCAL`, `KAKAO` |
| `operation` | 수행하던 연동 작업 | `STT`, `LLM`, `DELETE_AUDIO`, `UNLINK_ACCOUNT` |
| `httpStatus` | 외부 서비스의 HTTP 응답 상태. 우리 앱에 반환한 상태와 다름 | `401`, `429`, 응답 없거나 모르면 `0` |
| `providerCode` | 공급자 응답에서 허용한 오류 코드만 추출 | `invalid_api_key`, `insufficient_quota` |
| `reason` | 서버가 분류한 원인 | `AUTHENTICATION_FAILED`, `QUOTA_EXHAUSTED`, `TIMEOUT` |

`FailureDiagnostics`가 로그·Sentry에 공통으로 쓰는 허용 목록을 관리한다. 이벤트 생성과
전송 직전 양쪽에서 새 태그 값을 검사한다. 임의의 메시지·URL·파일명은 허용하지 않으며
분류할 근거가 없으면 `unknown` 또는 `UNCLASSIFIED`로 남긴다. 키·계정 식별자·음성 원문으로
분류값을 채우지 않는다. `httpStatus=0`은 성공이 아니라 사용 가능한 외부 HTTP 응답 없음이다.

백그라운드 수집 경계:

| `stage` | `failureCode` | 수집 상황 |
|---|---|---|
| `ACCOUNT_DELETION` | `ACCOUNT_DELETION_TASK_FAILED` | 파일 삭제·카카오 연결 해제 또는 완료 기록 실패. 기존 재시도 유지 |
| `ACCOUNT_DELETION` | `ACCOUNT_DELETION_BATCH_FAILED` | 작업 조회·재시도 상태 저장 등 배치 진행 실패 |
| `ASYNC_RECOVERY` | `ASYNC_RECOVERY_FAILED` | 미완료 음성 작업 복구 배치 실패 |
| `STORAGE_DELETION_RETRY` | `STORAGE_DELETION_BATCH_FAILED` | 파일 삭제 작업 조회 등 배치 진행 실패 |

개별 실패를 한 번 기록하고, 배치 진행이 실패하면 그 회차를 종료해 다음 스케줄 실행에서
다시 시도한다. 정상 실행·처리할 작업 없음은 Sentry 오류로 전송하지 않는다.
탈퇴 작업 실패 후 재시도 상태 저장까지 실패하면 서로 다른 두 실패가 각각 기록된다.
재시도 횟수·지연·DB 상태와 API 응답은 변경하지 않는다. 장기 정체나 누적 지연 감지는
이번 수집 범위가 아니며 별도의 기준·점검이 필요하다.

Sentry → Discord 알림 Action의 표시 태그에 `provider,operation,httpStatus,providerCode,reason`을
추가하면 원인 분류를 알림에서 볼 수 있다. 새 환경변수는 없다. staging·production 규칙을
분리하고 동일 Issue 재알림 간격은 예를 들어 5분으로 설정한다. 이 간격은 Sentry 저장 건수를
줄이지 않으며 서로 다른 Issue 전체의 알림 횟수를 제한하지 않는다.

호출 스택은 원인 조사에 쓰고 traceId는 Railway 로그와 대조한다.
SDK 초기화 전의 서버 시작 실패는 Railway 배포 로그에서 확인한다.

스테이징에 배포한 뒤 SENTRY_TEST_EVENT_ENABLED=true로 재배포하고 Sentry Issues에서
SENTRY_TEST_EVENT 태그, staging 환경, 배포 커밋과 개인정보 포함 여부를 확인한다.
수신 확인 후 변수를 false로 복구한다. true인 동안 재시작할 때마다 한 건씩 발생한다.
production 환경에서는 이 테스트 옵션이 동작하지 않는다. 의도적으로 장애를 일으키는 공개 API는 추가하지 않는다.

운영 적용 전 수집 항목·저장 지역에 맞춰 개인정보처리방침과 스토어 신고를 갱신한다.
운영의 DSN·환경 설정 후 배포하며, Flutter SDK 연동과 APK 업데이트는 별도 작업이다.
