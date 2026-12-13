# Sentry 알림 수신기

Sentry Issue Alert를 받아 안전한 원인 분류만 추출하고, 한국어 세로형 Discord Embed로 전달하는
독립 Python 서비스다. AI 호출·자동 재시작·롤백 기능은 포함하지 않는다.
기존 Spring Boot와 Flutter 코드는 변경하지 않는다. 운영 endpoint 계약은
[API 계약](../docs/api-contract.md#518-독립-알림-수신기--운영용-추가-구현안)을 따른다.

## 핵심 흐름과 개념

```text
Sentry 알림 규칙
  → POST /webhooks/sentry
  → 원본 요청의 서명 확인
  → 프로젝트·환경 확인 및 안전한 태그 추출
  → SQLite outbox 저장 → 수신 응답
  → 별도 worker가 Discord 웹훅 전송
```

- **Webhook**: 어떤 일이 생겼을 때 상대 서비스의 URL로 HTTP 요청을 보내는 방식.
- **HMAC 서명**: Sentry Client Secret과 원본 요청 바이트로 계산한 값을 비교해 출처·본문 변조를 확인한다.
  JSON을 다시 직렬화한 값으로 검증하면 안 된다. DSN이나 API 토큰과 다른 비밀값이다.
- **정규화**: 원본 알림 전체를 전달하지 않고 필요한 분류만 꺼내 정해진 형식으로 바꾼다.
- **Embed**: Discord의 제목·색상·항목이 있는 카드. 각 항목의 `inline=false`로 세로 배치한다.
- **Outbox**: 전송할 메시지를 먼저 저장하는 대기열. 저장 성공 후 수신 응답하므로 재시작 후에도 이어 보낼 수 있다.
- **중복 방지**: project + event ID를 해시한 고유 키로 같은 이벤트가 여러 번 전달되는 것을 줄인다.
- **재시도**: 네트워크·서버 오류·429는 최대 5회 시도한다. 429의 Retry-After 동안 같은
  Discord 웹훅의 모든 전송을 멈추고, 대기 중 다른 항목의 시도 횟수를 소모하지 않는다.
  공통 대기 만료 시각은 SQLite에 저장해 재시작 후에도 유지한다. 웹훅 URL은 해시로만 식별한다.

코드 읽기 순서는 `receiver.py`의 `handle` → `normalize` → `Outbox.enqueue` → `deliver_once` →
`send_discord`다. 나중에 AI 진단을 붙일 때는 원문 대신 정규화된 정보만 받는 별도 단계를 추가한다.

## 환경변수

아래 값은 **새 수신기 서비스**에 설정한다. 기존 백엔드 환경변수에 추가하는 것이 아니다.

| 변수 | 값·용도 |
|---|---|
| `SENTRY_CLIENT_SECRET` | Sentry Internal Integration의 Client Secret. 요청 서명 검증용 |
| `DISCORD_WEBHOOK_URL` | Discord 채널에서 발급한 incoming webhook URL |
| `SENTRY_ORGANIZATION` | Sentry 조직 slug. 안전한 상세 링크를 생성하는 데 사용 |
| `SENTRY_PROJECT_ID` | 대상 백엔드의 숫자 project ID. 이름·DSN이 아님 |
| `SENTRY_ALLOWED_ENVIRONMENTS` | 처음에는 `staging`. 운영 추가 시 `staging,production` |
| `STATE_PATH` | 로컬 기본 `state/alerts.sqlite3`. Railway 운영은 `/data/alerts.sqlite3` |
| `PORT` | 로컬 기본 `8080`. Railway가 주입하는 값 사용 |

비밀값은 Railway Variables 또는 커밋하지 않는 `.env`에 보관한다. 요청 본문·헤더·URL을
진단용 외부 웹훅 확인 서비스에 보내지 않는다. 실제 비밀값을 테스트 데이터로 사용하지 않는다.

## 로컬 실행·검증

Python 3.12 이상을 사용한다. Docker 실행 기준 버전은 3.12다.

```bash
cd alert-receiver
python3 -m venv .venv
source .venv/bin/activate
python -m pip install -r requirements.txt
python -m pip check
python -m compileall -q receiver.py gunicorn.conf.py tests
python -m unittest discover -s tests -v
```

실제 로컬 실행에는 `.env.example`을 `.env`로 복사하고 값을 채운 뒤 실행한다.
환경변수는 파일에서 자동으로 읽지 않는다.

```bash
set -a
source .env
set +a
gunicorn --config gunicorn.conf.py 'receiver:create_app()'
```

테스트는 가짜 sender를 사용하며 실제 Sentry·Discord를 호출하지 않는다. 실제 웹훅 전송은
배포 후 사용자가 연결해 검증한다. 가상환경과 SQLite 파일은 git·Docker context에서 제외한다.

## Railway 배포 순서

1. 코드 리뷰·CI와 API Issue #126의 담당자 확인 후 새 서비스를 만든다.
   기존 백엔드와 같은 저장소를 연결하되 Root Directory를 `/alert-receiver`로 지정한다.
   이 디렉터리의 Dockerfile을 사용하고 기존 백엔드 Start Command를 복사하지 않는다.
2. 수신기용 공개 HTTPS 도메인을 확보한다. Sentry에서 Organization Settings → Integrations →
   Custom/Internal Integration을 생성하고 Alert Rule Action을 활성화한다.
   Webhook URL은 `https://수신기도메인/webhooks/sentry`다. Client Secret을 수신기 변수에 넣는다.
   도메인·Secret이 준비되기 전에는 첫 배포가 성공하지 않을 수 있으므로 준비 후 다시 배포한다.
3. 위 환경변수를 설정하고 별도 Volume을 `/data`에 연결한다.
   `STATE_PATH=/data/alerts.sqlite3`, replica 1개, Gunicorn worker 1개를 유지한다.
   공유 SQLite를 여러 프로세스에서 초기화하는 구성은 지원하지 않는다.
   Serverless는 끄고 수신·전송 worker가 계속 실행되게 한다.
4. Healthcheck Path는 `/health`로 지정한다. 기존 백엔드 readiness 경로와 다르다.
   DB와 worker가 정상이면 UP이다. Discord 연결 성공이나 모든 메시지 전송 완료를 보장하는 지표는 아니다.
5. Sentry의 staging 알림 규칙에 `Send a notification via an integration`으로 새 Internal Integration을
   추가한다. Issue lifecycle webhook은 켜지 않아도 된다. 서명이 없는 legacy Webhook Plugin은 사용하지 않는다.
6. staging 테스트 이벤트를 발생시켜 Sentry 이벤트 → 수신기 `delivery_sent` 로그 → Discord 카드까지 확인한다.
   시작 테스트는 원인 태그가 unknown이어도 정상이다. 실제 STT 인증 실패 등은 원인 태그 검증에 사용한다.
7. 새 메시지 수신을 확인한 뒤 해당 알림 규칙의 기존 `Send a Discord notification` 동작을 제거한다.
   확인 전까지는 기존 동작을 유지한다. 같은 채널로 두 동작을 보내면 두 메시지가 오는 것이 정상이다.

테스트 후 `SENTRY_TEST_EVENT_ENABLED=false` 복구는 기존 백엔드 서비스에서 한다.
수신기에는 이 변수가 없다. 수신기만 추가해도 메모리·Volume 사용료가 생기므로 별도 사용량을 확인한다.
Volume이 붙은 수신기 재배포에는 짧은 중단이 있을 수 있다. 이 작업으로 백엔드 배포 방식은 바뀌지 않는다.

## 전달 보장과 실패 조사

- 유효한 요청은 **메시지 저장 성공 후** 응답한다. 저장 불가·큐 포화·worker 중단 시 503을 반환한다.
- 최대 1MiB 본문만 받는다. 프로젝트·환경이 다르거나 대상 이벤트가 아니면 무시 응답한다.
- 이벤트 원문·사용자·요청·예외 메시지·임의 태그·payload의 URL은 저장하지 않는다.
  링크는 설정된 조직과 숫자 issue ID로 새로 만든다. Discord 목적지도 설정된 discord.com 웹훅으로 고정한다.
- 같은 project+event의 중복은 7일 보관 기간 동안 차단한다. 다른 알림 규칙으로 들어온 같은 이벤트도 합친다.
  Sentry의 알림 간격은 별도로 유지한다. 원문 타임스탬프 검증은 없으며 서명과 중복 키로 재전송을 처리한다.
- 전송 도중 프로세스가 종료되면 시작 시 미완료 항목을 재시도한다. Discord가 받은 직후 저장 전에 죽거나
  응답이 유실되면 중복 메시지가 생길 수 있다. exactly-once는 보장하지 않는다.
- 401·403·404 등 재시도로 해결되지 않는 거절이나 최대 시도 초과는 `failed` 상태로 보관한다.
  자동 무한 재시도하지 않는다. 성공 메시지 본문은 즉시 지우고 성공·실패 기록은 수신 시 7일 경과분을 정리한다.
  미전송·실패 항목은 최대 1000개다. 7일은 첫 수신 시각 기준이다.
- 로그는 `delivery_sent`, `delivery_retry`, `delivery_failed`, `delivery_worker_failed`,
  `outbox_unavailable`과 고정 상태·횟수만 남긴다. URL이나 예외 문자열을 출력하지 않는다.
  worker 중단은 `/health`가 DOWN으로 표시한다. 개별 영구 실패는 로그·DB 상태를 확인해야 한다.
- 웹훅 삭제·권한 문제를 고친 뒤 failed 항목을 재처리하려면, 단일 서비스가 소유한 같은 DB에서
  상태를 확인하고 선택적으로 `state='pending', attempts=0, next_at=0`으로 바꾼다.
  이 조작은 실제 Discord 메시지를 다시 전송할 수 있으므로 운영자가 범위를 정해서 수행한다.

참고: [Sentry 서명 검증](https://docs.sentry.io/integrations/integration-platform/webhooks/),
[Issue Alert 형식](https://docs.sentry.io/integrations/integration-platform/webhooks/issue-alerts/),
[Discord Embed](https://docs.discord.com/developers/resources/message#embed-object).
