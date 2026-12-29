# API 계약

문서 정리 기준일: 2026-12-15. 기존 요청·응답·오류·인증 계약은 변경하지 않았다.
코드 구현 여부와 환경별 배포·실기기 QA 완료 여부는 구분한다.

이 문서는 Flutter와 Spring Boot 사이의 **단일 API 계약(source of truth)**이다.
프론트는 이 문서의 예시 JSON으로 Mock을 만들고, 백엔드는 동일한 필드와 상태값을
구현한다. `확정`으로 표시된 계약만 현재 구현 기준으로 사용한다. `초안`은 이후
개발을 위한 요구사항이며, 프론트와 백엔드 구현·테스트·Mock이 함께 준비되기 전에는
실제 endpoint를 호출하거나 현재 응답 모델에 적용하지 않는다.

- Base URL: `/api/v1`
- 인증: `Authorization: Bearer {accessToken}`
- Content-Type: 기본 `application/json`, 녹음 업로드는 `multipart/form-data`
- 문서 범위: 모바일 API와 별도 경로의 운영 인터페이스. 사진 기능은 미구현 초안이다.

## 1. 공개 정책과 미확정 계약

현재 공개 정책은 `MUTUAL_SUBMISSION`이다. 부모와 자녀가 모두 답하면
`REVEALED`가 되고, 한쪽이라도 답하지 않았다면 상대방 답변을 공개하지 않는다.
클라이언트가 이를 다시 계산하지 않도록 모든 조회 응답에 서버가 계산한
`revealStatus`와 `canViewPartnerAnswer`를 내려준다.

프론트는 다음 상태를 모두 표시한다.

- `WAITING_FOR_PARENT`: 부모 답변 대기
- `WAITING_FOR_CHILD`: 자녀 답변 대기
- `WAITING_FOR_BOTH`: 양쪽 답변 대기
- `REVEALED`: 상대 답변 공개

공개된 답변은 수정할 수 없고 `409 ANSWER_LOCKED`를 반환한다. `SKIPPED`는 예약
enum이지만 현재 화면에는 건너뛰기 동작을 노출하지 않는다. 프론트는 항상 서버의
`revealStatus`와 `canViewPartnerAnswer`만 신뢰한다.

### 1.1 출시 준비 기능 — 개발 초안

미구현 사진 제안은 [사진 API 초안](proposals/photo-api.md)으로 분리했다.
구현·담당자 확인 전 현재 API로 사용하지 않는다.

**답변 삭제 단위 (2026-11-10 개발 회의 결정)**: 부모와 자녀는 각자 **본인 답만
개별로** 삭제한다. 부모는 본인 녹음(5.12), 자녀는 본인 텍스트 답(5.15)을 지우며,
하루치 이야기(질문과 양쪽 답)를 한 번에 지우는 기능은 두지 않는다. 한쪽 답을 지워도
이야기는 지난 이야기·월별 목록에 남고, 지운 쪽 답만 `availability=DELETED`로
반환한다.

### 1.2 카카오 로그인·기록 복구 — 확정

[API Issue #73](https://github.com/ApptiveDev/hear-your-story/issues/73)에서 다음 기준을
확정했다.

1. 본인 확인 수단은 Kakao OpenID Connect다. 계정 식별자는 `KAKAO + sub`이며
   이메일·전화번호·기기 정보로 사용자를 식별하지 않는다.
2. 실제 운영 데이터가 없으므로 기존 `deviceId` 계정은 자동 연결하거나 병합하지
   않는다. 카카오 가입을 완료한 계정부터 기기 변경 복구를 보장한다.
3. access token은 30분, refresh token은 30일 동안 유효하다. refresh token은
   재발급 시 회전하고 로그아웃 시 폐기한다.
4. 같은 카카오 계정으로 로그인하면 기존 User를 찾으므로 User에 연결된 Pair와 지난
   이야기를 그대로 조회할 수 있다.
5. 카카오 ID token의 서명·발급자·앱 키·만료 및 서버 발급 일회용 nonce를 백엔드에서 검증한다. 카카오 토큰을
   우리 API의 인증 토큰으로 직접 사용하지 않는다.

### 1.3 푸시 알림 설정·기기 토큰 — 개발 초안

[API Issue #133](https://github.com/ApptiveDev/hear-your-story/issues/133)과
[프론트 PR #134](https://github.com/ApptiveDev/hear-your-story/pull/134)의 제안을 기준으로
작업 브랜치에 저장 API·발송 처리·프론트 연동을 구현했다. 실환경 QA와 담당자 합의 전에는
확정 API로 취급하거나 앱의 `PUSH_NOTIFICATION_API`를 활성화하지 않는다.

| 메서드·경로 (Base URL `/api/v1`) | 용도 | 성공 응답 |
|---|---|---|
| `GET /users/me/notification-settings` | 본인 알림 설정 조회 | 200 설정 JSON |
| `PUT /users/me/notification-settings` | 본인 알림 설정 저장 | 200 설정 JSON |
| `PUT /users/me/push-token` | 본인 기기 토큰 등록 | 204 |
| `DELETE /users/me/push-token` | 본인 기기 토큰 해제 | 204 |

모든 경로는 access token이 필요하다. 설정 요청·응답 예시와 기존·신규 사용자 기본값:

```json
{
  "questionReminderEnabled": true,
  "questionReminderTime": "20:00",
  "partnerAnswerEnabled": true
}
```

시간은 `Asia/Seoul`의 24시간제 `HH:mm`(10분 단위)이다.
PUT에 세 필드가 모두 필요하며 유효하지 않은 값은 `400 VALIDATION_ERROR`다.

기기 토큰 등록·해제 요청:

```json
{"token": "example-fcm-token"}
```

등록은 멱등하며 같은 토큰은 한 사용자에게만 연결한다. 계정 변경 시 현재 인증 사용자에게
이전하고, 해제는 본인 토큰에만 적용하며 이미 없는 토큰도 204를 반환한다.
등록·해제 요청의 토큰은 공백 없는 1~4096자 문자열로 제한하며 응답·URL·로그에 노출하지 않는다. 회원 탈퇴 요청 트랜잭션에서 본인의
기기 토큰을 모두 삭제하고 알림 설정의 개인 선택값을 초기화한다.

발송은 활성 계정끼리 연결된 활성 Pair에만 적용한다. 질문 알림은 본인이 아직 제출하지
않았을 때 설정 시각 이후 같은 한국 날짜에 하루 한 번 계획한다. 앱을 열지 않아 아직
Assignment가 없어도 받을 수 있다. 설정 시각에 서버가 중단됐으면 같은 날 재개 후 처리한다.
Assignment가 없으면 §5.4와 같은 질문 선택 규칙으로 오늘 제공할 활성 질문이 있는지
계획·발송 직전에 확인한다. 날짜별 질문 부재·비활성 또는 순차 회차 소진 시 알림을 제외하며,
알림을 위해 Assignment를 미리 생성하거나 기존 Assignment의 질문을 바꾸지 않는다.
삭제한 제출도 이미 제출한 것으로 보아 다시 답하라는 알림을 보내지 않는다.

상대방 답변 알림은 그날 질문의 첫 제출에만 계획한다. 재녹음·글 수정에는 추가하지 않고,
본인도 제출했으면 `STORY_REVEALED`, 아직이면 `PARTNER_ANSWERED`다. 대기 중 본인이
제출하면 발송 직전에 공개 알림으로 갱신한다. 어느 쪽 답변이든 삭제됐으면 보내지 않는다.

FCM payload는 `notification.title`, `notification.body`, `data.type`을 사용한다.
잠금 화면에 이름·질문·답변을 넣지 않으며 Android 우선순위는 high다.

| `data.type` | 제목 | 본문 |
|---|---|---|
| `QUESTION_REMINDER` | 오늘의 질문이 도착했어요 | 편할 때 이야기를 들려주세요 |
| `PARTNER_ANSWERED` | 상대방의 답변이 도착했어요 | 나도 답하면 함께 열려요 |
| `STORY_REVEALED` | 두 사람의 이야기가 열렸어요 | 지금 함께 확인해 보세요 |

제출과 같은 DB 트랜잭션에 발송 대기열을 저장하고 별도 스케줄러에서 처리한다.
기기별 중복 계획을 막고, 전송 전 설정·계정·Pair·답변 삭제·토큰 소유자를 재확인한다.
로그아웃으로 해제된 기기, 다른 사용자에게 이전된 토큰, 날짜가 지난 알림은 제외한다.
일시 실패는 최대 5회 시도하고 `UNREGISTERED` 토큰은 삭제한다. FCM 전달 후 응답 기록 전
서버가 중단되면 중복 전송 가능성이 있으므로 정확히 한 번의 도착을 보장하지 않는다.
앱이 꺼져 있을 때도 표시되도록 notification payload를 사용하며 TTL은 다음 한국 자정까지다.

서버 `PUSH_NOTIFICATION_ENABLED`와 실제 앱 `PUSH_NOTIFICATION_API`는 기본 `false`다.
FCM 자격증명 구성, 담당자 확인, staging 실기기 QA와 개인정보 처리방침 반영 후 켠다.
환경 설정·재시도·보관 및 활성화 순서는 [운영 안내](push-notification-operations.md)를 따른다.

## 2. 공통 규칙

### 2.1 ID와 시간

- 모든 ID는 JSON `string`이다. `usr_`, `pair_`, `asg_` 등의 접두사는 예시일
  뿐이므로 클라이언트가 ID 내부 구조를 해석하지 않는다.
- 날짜는 `YYYY-MM-DD`, 시각은 UTC offset이 포함된 ISO-8601 문자열이다.
- 일일 질문 배정·날짜 경계의 기준 시간대는 `Asia/Seoul`이다.

```json
{
  "id": "asg_01J8M6WQ0G5D6S8KZC8V2J2X5P",
  "assignedDate": "2026-09-24",
  "createdAt": "2026-09-24T09:30:00+09:00"
}
```

### 2.2 필드와 HTTP 상태

- 필드 이름은 `camelCase`를 사용한다.
- 값이 아직 없지만 의미 있는 필드는 `null`로 내려준다.
- 권한 때문에 공개할 수 없는 상대방 데이터는 필드 자체를 생략한다.
- 생성 `201`, 비동기 처리 시작 `202`, 정상 조회·수정 `200`, body 없는 성공
  `204`를 사용한다.
- 프론트는 화면 분기를 HTTP 문구가 아니라 `errorCode`와 상태 enum으로 처리한다.

### 2.3 공통 에러 응답

```json
{
  "timestamp": "2026-09-24T10:15:30+09:00",
  "status": 400,
  "errorCode": "INVALID_AUDIO_FORMAT",
  "message": "m4a(AAC) 형식의 녹음 파일만 업로드할 수 있습니다.",
  "path": "/api/v1/assignments/asg_123/parent-recording",
  "traceId": "01J8M7N6XH7VMM5T0J7D4A6W9K",
  "fieldErrors": [
    { "field": "audioFile", "reason": "unsupported_content_type" }
  ]
}
```

`fieldErrors`가 없으면 빈 배열 `[]`을 내려준다.

| HTTP | 대표 `errorCode` | 의미 |
|---|---|---|
| 400 | `VALIDATION_ERROR`, `INVALID_AUDIO_FORMAT`, `INVALID_IMAGE_FORMAT` | 요청값 오류 |
| 401 | `UNAUTHORIZED`, `TOKEN_EXPIRED`, `KAKAO_ID_TOKEN_INVALID`, `REGISTRATION_TOKEN_INVALID`, `REFRESH_TOKEN_INVALID` | 토큰 없음·만료·위조·폐기 |
| 403 | `ROLE_NOT_ALLOWED`, `PAIR_ACCESS_DENIED`, `RESOURCE_ACCESS_DENIED` | 역할·소유권 오류 |
| 404 | `USER_NOT_FOUND`, `ASSIGNMENT_NOT_FOUND`, `RECORDING_NOT_FOUND`, `ANSWER_NOT_FOUND`, `PHOTO_NOT_FOUND`, `INVITE_CODE_NOT_FOUND`, `TODAY_ASSIGNMENT_NOT_FOUND` | 리소스 없음 |
| 409 | `ALREADY_PAIRED`, `PAIR_NOT_FOUND`, `INVITE_CODE_USED`, `INVITE_CODE_EXPIRED`, `ANSWER_LOCKED`, `ACCOUNT_DELETION_IN_PROGRESS`, `KAKAO_ACCOUNT_ALREADY_REGISTERED` | 현재 상태와 충돌 |
| 413 | `AUDIO_FILE_TOO_LARGE`, `IMAGE_FILE_TOO_LARGE` | 파일 크기 초과 |
| 422 | `AUDIO_DURATION_OUT_OF_RANGE`, `IMAGE_DIMENSION_OUT_OF_RANGE` | 파일 제약 조건 오류 |
| 429 | `RATE_LIMITED` | 요청 빈도 제한 |
| 500 | `INTERNAL_ERROR` | 서버 내부 오류 |
| 502 | `AI_PROVIDER_ERROR`, `STORAGE_ERROR` | 외부 연동 오류 |

### 2.4 인증과 권한

- `POST /auth/kakao`, `POST /auth/refresh`, `POST /auth/logout`, `POST /users`는
  access token 없이 호출한다. 가입에는 `POST /auth/kakao`에서 받은 가입용 토큰이
  필요하고, 로그아웃에는 폐기할 refresh token이 필요하다.
- 서버가 HS256 JWT access token을 발급한다. payload에는 `sub`(userId),
  `role`, `iat`, `exp`만 넣는다. access token의 유효기간은 30분이다.
- refresh token의 유효기간은 30일이다. 원문은 앱의 보안 저장소에만 두고 서버에는
  SHA-256 해시만 저장한다. 갱신하면 기존 token을 폐기하고 새 token으로 회전한다.
- 가입용 토큰의 유효기간은 10분이며 카카오 `sub`와 `purpose=REGISTER`만 담는다.
  일반 인증이 필요한 API에는 사용할 수 없다.
- 카카오 ID token은 Kakao JWKS로 RS256 서명을 확인하고 `iss`, `aud`, `iat`, `exp`를
  검증한다. 서버 환경변수의 Native App Key와 `aud`가 일치해야 한다.
- `pairId`는 가능한 한 토큰의 현재 사용자로부터 서버가 찾는다. 요청자가 해당
  Pair/Assignment의 구성원인지 모든 API에서 검사한다.

### 2.5 수정·재시도·중복 요청

- 자녀 답변은 공개 전까지 같은 `PUT` 요청으로 수정할 수 있다.
- 부모 녹음은 공개 전까지 같은 `PUT` 요청으로 재녹음할 수 있다. 새 녹음이
  정상 업로드된 뒤 이전 파일을 대체한다.
- 공개 이후 수정 요청은 `409 ANSWER_LOCKED`를 반환한다. 이 정책은 회의 결과에
  따라 변경될 수 있다.
- `PUT` 엔드포인트는 동일 요청을 다시 보내도 최종 상태가 하나만 남도록 한다.
- 녹음 업로드에는 `Idempotency-Key` 헤더를 권장한다. 같은 키의 재요청은 새
  Recording을 만들지 않고 최초 응답을 반환한다.

### 2.6 녹음 파일

- 파일 확장자·코덱: `.m4a`, AAC-LC
- 허용 MIME: `audio/mp4`, `audio/m4a`, `audio/aac`
- 권장 길이: 30~60초, MVP 허용 길이: 1~60초
- 최대 크기: 10 MiB
- 업로드 필드명: `audioFile`
- 원본은 비공개 R2 bucket에 저장한다. DB에는 공개 URL이 아닌 object key를
  저장하고, 조회 시 만료 시간이 짧은 signed URL을 반환한다.

다음 일시정지 요구사항은 프론트 개발 초안이다.

- 일시정지·이어 녹음은 Flutter 앱 내부 동작이다. 여러 번 일시정지하더라도 앱은
  재생 가능한 `.m4a` 파일 **하나**를 만들고 기존 업로드 API를 한 번 호출한다.
- 60초 제한은 일시정지한 시간을 제외한 실제 녹음 시간의 합으로 계산한다.
- 녹음 조각을 서버에 따로 업로드하거나 서버에서 합치는 방식은 이 계약 범위가
  아니다.

### 2.7 녹음 처리와 폴링

`processingStatus` 값:

```text
UPLOADED -> STT_PROCESSING -> STT_DONE -> LLM_PROCESSING -> READY
                                                        \-> FAILED
              각 단계의 복구 불가능한 오류 -----------> FAILED
```

- 프론트는 최초 30초 동안 3초, 이후 5초 간격으로 조회한다.
- `READY` 또는 `FAILED`이면 폴링을 종료한다.
- 총 60초가 지나면 폴링을 멈추고 "처리 중" 화면을 보여준다. 사용자가 다시
  진입하면 상태를 재조회한다.
- 앱이 백그라운드로 가면 폴링을 중지하고 복귀할 때 재조회한다.

AI 처리는 제출 여부와 분리한다. R2 업로드가 성공하면 부모는 `SUBMITTED`이며,
STT/LLM이 실패해도 원본 음성은 보존한다. 공개 정책상 상대에게 공개 가능한
상태라면 원본 음성을 재생할 수 있고, `sttText`/`summaryText`는 `null`,
`processingNotice`에는 실패 안내를 내려준다. **AI 실패 때문에 가족 답변 전체를
영구 차단하지 않는다.**

### 2.8 페이지네이션

- `cursor`는 서버가 만든 불투명한 Base64URL 문자열이다.
- 클라이언트는 cursor를 해석하거나 직접 생성하지 않는다.
- 기본 `limit=20`, 최대 `50`이다.

```json
{
  "items": [],
  "nextCursor": "MjAyNi0wOS0wMVQwMDowMDowMFo6c3RvcnlfMTIz",
  "hasNext": true
}
```

### 2.9 사진 파일 — 초안, 미구현

[사진 API 초안](proposals/photo-api.md)을 참고한다. 현재 제공하는 API가 아니다.

## 3. 상태 enum

| 이름 | 값 |
|---|---|
| `Role` | `PARENT`, `CHILD` |
| `SubmissionStatus` | `NOT_SUBMITTED`, `SUBMITTED`, `SKIPPED` |
| `ProcessingStatus` | `UPLOADED`, `STT_PROCESSING`, `STT_DONE`, `LLM_PROCESSING`, `READY`, `FAILED` |
| `TtsStatus` | `NOT_REQUESTED`, `PROCESSING`, `READY`, `FAILED` |
| `RevealStatus` | `WAITING_FOR_PARENT`, `WAITING_FOR_CHILD`, `WAITING_FOR_BOTH`, `REVEALED` |
| `AnswerAvailability` | `AVAILABLE`, `DELETED` |

`SKIPPED`는 공개 정책 회의에 대비해 enum에 예약하지만, 확정 전에는 클라이언트가
건너뛰기 버튼을 노출하지 않는다.

## 4. 확정 API 목록

경로는 Base URL `/api/v1` 기준이다. 공개·가입용·refresh 인증의 세부 조건은 각 상세 절을 따른다.

| 메서드·경로 | 역할·인증 | 용도 |
|---|---|---|
| `GET /health` | 공개 | 서버 상태 |
| `POST /auth/kakao/challenges` | 공개 | 로그인 일회용 확인값 발급 |
| `POST /auth/kakao` | 공개 | 카카오 로그인·가입 필요 여부 확인 |
| `POST /users` | 가입용 토큰 | 카카오 신규 가입 완료 |
| `POST /auth/refresh` | refresh token | 토큰 회전 갱신 |
| `POST /auth/logout` | refresh token | 토큰 폐기 |
| `GET /users/me` | 공통 | 내 계정·연결 상태 복구 |
| `PATCH /users/me` | 공통 | 내 이름 변경 |
| `POST /pairs/invitations` | 자녀 | 초대 코드 발급 |
| `POST /pairs/join` | 부모 | 초대 코드로 연결 |
| `GET /today` | 공통 | 오늘 질문·제출·공개 상태 |
| `PUT /assignments/{assignmentId}/parent-recording` | 부모 | 녹음 제출·교체 |
| `GET /recordings/{recordingId}` | 부모 | STT·LLM 처리 상태 |
| `PUT /assignments/{assignmentId}/child-answer` | 자녀 | 글 답변 제출·수정 |
| `GET /answers/{answerId}/audio` | 부모 | 자녀 답변 TTS 조회 |
| `GET /stories?cursor=&limit=` | 공통 | 지난 이야기 페이지 조회 |
| `GET /stories?month=YYYY-MM` | 공통 | 지난 이야기 월별 조회 |
| `DELETE /recordings/{recordingId}` | 본인 작성자 | 부모 녹음 삭제 |
| `DELETE /answers/{answerId}` | 본인 작성자 | 자녀 답변 삭제 |
| `DELETE /users/me` | 공통 | 회원 탈퇴 요청 |

`GET /questions/today`와 `GET /today?pairId=`는 사용하지 않는다. Pair는 인증 사용자로부터 결정한다.
미구현 기능은 확정 목록에 포함하지 않는다.

### 운영 인터페이스 — 모바일 API와 별도

아래 경로에는 `/api/v1` 접두어가 없으며, 모바일 공통 오류 JSON을 적용하지 않는다.

| 서비스 | 경로 | 인증·응답 | 상세 |
|---|---|---|---|
| 백엔드 | `GET /actuator/health/readiness` | 공개 GET, Actuator 상태 JSON | 5.0 |
| 백엔드 | `/account-deletion` 및 OAuth 콜백 | 웹 세션·CSRF, HTML·리다이렉트 | 5.17 |
| 알림 수신기 | `POST /webhooks/sentry` | Sentry HMAC 서명, 수신기 상태 JSON | 5.18 |
| 알림 수신기 | `GET /health` | 공개, DB·worker 상태 JSON | 5.18 |

## 5. API 상세와 예시 JSON

### 5.0 서버 상태 — `GET /health`

인증 없이 호출한다.

응답 `200 OK`:

```json
{
  "status": "UP",
  "timestamp": "2026-09-24T09:00:00+09:00"
}
```

#### 운영 배포 준비 상태 — `GET /actuator/health/readiness`

[API Issue #122](https://github.com/ApptiveDev/hear-your-story/issues/122)에서 관리한다.
코드에 구현된 운영 인터페이스다. 환경별 배포·연결 검증은 운영 안내와 해당 환경의 기록을 따른다.
이 경로에는 `/api/v1` 접두어가 없다. Flutter에서 호출하지 않으므로 앱 DTO·모델·Mock은
변경하지 않는다. 기존 `GET /api/v1/health`의 응답은 유지한다.

Railway가 새 배포로 트래픽을 전환하기 전에 호출한다. `GET`만 인증 없이 허용하며
애플리케이션의 `readinessState`와 DB 연결(`db`)을 함께 검사한다.
공급자 API(OpenAI·R2)는 이 검사에서 호출하지 않는다.

요청 수신 준비 완료 및 DB 정상 — `200 OK`:

```json
{"status":"UP"}
```

DB 연결 실패 — `503 Service Unavailable`:

```json
{"status":"DOWN"}
```

요청 수신 거부 상태 — `503 Service Unavailable`:

```json
{"status":"OUT_OF_SERVICE"}
```

두 상태가 동시에 발생하면 `DOWN`이 우선한다. 위 응답은 Actuator 상태 응답이므로
2.3의 업무 API 공통 에러 형식을 사용하지 않는다. DB 정보·예외·구성요소 상세는
인증 여부와 관계없이 반환하지 않는다. 다른 `/actuator` 경로는 일반 앱 사용자에게도
접근을 허용하지 않는다. 애플리케이션이 아직 HTTP 요청을 받을 수 없는 시작 단계에는
응답 자체가 없을 수 있다.

배포 순서와 Railway 설정은 [백엔드 운영 안내](../backend/README.md#railway-배포-준비-상태)를 따른다.

### 5.1 카카오 가입 완료 — `POST /users`

`POST /auth/kakao`가 `REGISTRATION_REQUIRED`를 반환한 사용자만 호출한다.

**가입 연령 확인 확정 — [API Issue #108](https://github.com/ApptiveDev/hear-your-story/issues/108)**:
PR #109에서 프론트 확인 UI·요청·Mock·테스트와 서버 검증을 함께 병합했다.
가입 요청에는 아래 필수 확인값을 포함한다. 성공 응답·로그인·갱신 계약은 유지한다.
기존 설치 앱은 이 필드가 없어 신규 가입이 거절되므로 최신 앱을 배포한다.

요청:

```json
{
  "name": "김영희",
  "role": "PARENT",
  "registrationToken": "short-lived-registration-token",
  "age14OrOlderConfirmed": true
}
```

| 항목 | 기준 |
|---|---|
| `age14OrOlderConfirmed` | 필수 Boolean. 부모·자녀 모두 본인이 만 14세 이상이라고 확인한 경우에만 `true` |
| 누락·`null` | `400 VALIDATION_ERROR`, `fieldErrors`에 `field=age14OrOlderConfirmed`, `reason=not_null` |
| `false` | `400 VALIDATION_ERROR`, 같은 field에 `reason=assert_true` |
| 변환할 수 없는 잘못된 타입 | `400 VALIDATION_ERROR`, 기존 JSON 역직렬화 오류 처리 사용 |
| 거절 시 부작용 | 사용자 생성·서비스 access/refresh token 발급 없음. 유효한 가입용 토큰으로 실제 확인 후 재시도 가능 |
| 저장 | 생년월일·나이·확인값을 DB에 새로 보관하지 않음. migration 없음 |

확인 실패 예시(`timestamp`·`traceId`는 요청마다 서버가 생성):

```json
{
  "timestamp": "2026-11-28T02:00:00+09:00",
  "status": 400,
  "errorCode": "VALIDATION_ERROR",
  "message": "요청값이 올바르지 않습니다.",
  "path": "/api/v1/users",
  "traceId": "example-trace-id",
  "fieldErrors": [{"field": "age14OrOlderConfirmed", "reason": "assert_true"}]
}
```

이 값은 **자기 신고 확인**이며 실제 나이 인증이나 보호자 동의를 의미하지 않는다.
프론트는 기본 미체크로 제공하고 실제 체크 결과를 전달한다. `true` 하드코딩·자동 체크·
누락 시 기본 허용을 하지 않는다. 카카오 식별정보를 받기 전부터 연령 안내·확인이 이뤄지도록
가입 흐름에서 제어해야 하며, 서버가 프론트의 체크 화면 자체를 증명할 수는 없다.
기존 가입자의 로그인·refresh를 소급 차단하거나 기존 사용자를 연령 인증된 것으로 표시하지 않는다.

응답 `201 Created`:

```json
{
  "user": {
    "id": "usr_01J8M8A9G39WJMB5KVX46DP3FQ",
    "name": "김영희",
    "role": "PARENT",
    "pairingStatus": "UNPAIRED",
    "partnerName": null
  },
  "accessToken": "eyJhbGciOiJIUzI1NiJ9.example.signature",
  "refreshToken": "opaque-refresh-token",
  "tokenType": "Bearer",
  "expiresAt": "2026-11-14T09:30:00+09:00",
  "authStatus": "AUTHENTICATED"
}
```

가입용 토큰은 1회만 사용할 수 있다. 같은 카카오 계정이 이미 가입돼 있으면
`409 KAKAO_ACCOUNT_ALREADY_REGISTERED`, 위조됐거나 만료됐으면
`401 REGISTRATION_TOKEN_INVALID`를 반환한다.

### 5.2 초대 코드 발급 — `POST /pairs/invitations`

자녀 토큰이 필요하다. body는 없다.

응답 `201 Created`:

```json
{
  "invitationId": "inv_01J8M8HE0DE9EAP9FDMRFFGBS7",
  "inviteCode": "482913",
  "expiresAt": "2026-09-25T09:10:00+09:00"
}
```

- 숫자 6자리, 유효기간 24시간, 1회용이다.
- 미사용 코드가 있으면 새 코드를 계속 만들지 않고 기존 코드를 반환해도 된다.

### 5.3 초대 코드 참여 — `POST /pairs/join`

부모 토큰이 필요하다.

요청:

```json
{
  "inviteCode": "482913"
}
```

응답 `201 Created`:

```json
{
  "pair": {
    "id": "pair_01J8M8P8WTTDQMK99PQK7TGJE8",
    "parent": {
      "id": "usr_parent_123",
      "name": "김영희"
    },
    "child": {
      "id": "usr_child_456",
      "name": "김민지"
    },
    "pairedAt": "2026-09-24T09:15:00+09:00"
  }
}
```

실패:

| HTTP | `errorCode` | 상황 |
|---|---|---|
| 404 | `INVITE_CODE_NOT_FOUND` | 없는 숫자 |
| 409 | `INVITE_CODE_USED` | 이미 다른 부모가 쓴 숫자 |
| 409 | `INVITE_CODE_EXPIRED` | 유효 시간이 지난 숫자 |
| 409 | `ALREADY_PAIRED` | 부모 또는 숫자를 만든 자녀가 이미 연결됨 |

### 5.4 오늘 상태 — `GET /today`

질문 순차 배정·역할별 문구 변경은 [API Issue #111](https://github.com/ApptiveDev/hear-your-story/issues/111)에서 추적한다. 응답 필드·타입은 유지하며 프론트 담당자 확인 후 활성화한다.

- `question.text`는 조회자 역할 기준이다. 부모는 기본 문구, 자녀는 자녀용 문구를 받으며 자녀용 문구가 없거나 비어 있으면 기본 문구를 받는다. `GET /stories` 목록·월별 조회에도 동일하다.
- 부모·자녀는 서로 다른 문구를 보더라도 같은 질문 ID·Assignment를 공유한다. 제출·공개 정책은 유지한다.
- 자녀용 문구가 기본 문구와 다르면 `question.audioUrl`은 `null`이다. 부모용 안내 음성을 재사용하지 않는다.
- `QUESTION_SEQUENCE_ENABLED=false`(기본값)는 기존 날짜별 배정이다. `true`이면 새 Assignment 생성 시 한국 시간 페어링 완료일을 1일차로 계산해 해당 번호의 활성 질문을 배정한다. 매 한국 날짜 자정에 회차가 바뀌며 미접속·미답변일도 진행된다. 가입일·실제 응답 횟수로 계산하지 않는다.
- 기존 Assignment는 질문·답변을 유지한다. 새로 페어링하면 새 연결일 기준 1번부터 시작한다. 이미 연결된 페어는 실제 과거 연결일로 계산하므로 기능 활성화 당일이 무조건 1일차가 되지는 않는다.
- 해당 회차가 없거나 비활성이면 `404 TODAY_ASSIGNMENT_NOT_FOUND`이다. 자동 반복·이전 회차 대체는 하지 않는다. 100개 등록 시 101일차 이전에 질문을 추가해야 한다.

부모·자녀 공통 API다. `pairId` query parameter를 받지 않는다.

응답 `200 OK` — 아직 부모만 답한 예시:

```json
{
  "assignment": {
    "id": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
    "assignedDate": "2026-09-24",
    "question": {
      "id": "qst_045",
      "text": "어릴 때 가장 좋아했던 놀이는 무엇이었나요?",
      "category": "CHILDHOOD",
      "audioUrl": "https://cdn.example.com/questions/qst_045.mp3"
    }
  },
  "viewerRole": "PARENT",
  "parentSubmissionStatus": "SUBMITTED",
  "childSubmissionStatus": "NOT_SUBMITTED",
  "revealStatus": "WAITING_FOR_CHILD",
  "canViewPartnerAnswer": false,
  "myAnswer": {
    "type": "VOICE",
    "availability": "AVAILABLE",
    "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
    "processingStatus": "LLM_PROCESSING",
    "originalAudioUrl": "https://signed.example.com/rec_123.m4a?expires=...",
    "originalAudioExpiresAt": "2026-09-24T10:20:00+09:00",
    "sttText": "어릴 때는 동네에서 고무줄 놀이를...",
    "summaryText": null,
    "processingNotice": null
  },
  "myPhoto": null
}
```

상대 답변을 볼 수 없을 때는 `partnerAnswer` 필드를 **생략**한다. 공개 후에는
다음처럼 포함한다.

```json
{
  "assignment": {
    "id": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
    "assignedDate": "2026-09-24",
    "question": {
      "id": "qst_045",
      "text": "어릴 때 가장 좋아했던 놀이는 무엇이었나요?",
      "category": "CHILDHOOD",
      "audioUrl": "https://cdn.example.com/questions/qst_045.mp3"
    }
  },
  "viewerRole": "CHILD",
  "parentSubmissionStatus": "SUBMITTED",
  "childSubmissionStatus": "SUBMITTED",
  "revealStatus": "REVEALED",
  "canViewPartnerAnswer": true,
  "myAnswer": {
    "type": "TEXT",
    "availability": "AVAILABLE",
    "answerId": "ans_01J8M9DDP02MTHJY44YKN3ZE73",
    "text": "저는 놀이터에서 숨바꼭질하던 시간이 기억나요.",
    "ttsStatus": "READY"
  },
  "partnerAnswer": {
    "type": "VOICE",
    "availability": "AVAILABLE",
    "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
    "processingStatus": "READY",
    "originalAudioUrl": "https://signed.example.com/rec_123.m4a?expires=...",
    "originalAudioExpiresAt": "2026-09-24T10:20:00+09:00",
    "sttText": "어릴 때는 동네에서 고무줄 놀이를 했지.",
    "summaryText": "어린 시절 동네 친구들과 고무줄 놀이를 즐겼어요.",
    "processingNotice": null
  },
  "myPhoto": {
    "photoId": "photo_child_01J8MB2KVDBM2YEN9K2H6P7B0T",
    "url": "https://signed.example.com/photos/child-original.jpg?expires=...",
    "thumbnailUrl": "https://signed.example.com/photos/child-thumb.webp?expires=...",
    "expiresAt": "2026-09-24T10:20:00+09:00"
  },
  "partnerPhoto": {
    "photoId": "photo_parent_01J8MB1AC0F5K7J4B1S2ZQ8W3R",
    "url": "https://signed.example.com/photos/parent-original.jpg?expires=...",
    "thumbnailUrl": "https://signed.example.com/photos/parent-thumb.webp?expires=...",
    "expiresAt": "2026-09-24T10:20:00+09:00"
  }
}
```

`myPhoto`는 없으면 `null`이다. 상대 사진은 공개 전에는 필드 자체를 생략하고,
`canViewPartnerAnswer=true`일 때만 `partnerPhoto`를 `null` 또는 사진 객체로 반환한다.

페어링 전에는 `409 PAIR_NOT_FOUND`, 오늘 질문이 아직 배정되지 않았다면
`404 TODAY_ASSIGNMENT_NOT_FOUND`를 반환한다.

### 5.5 부모 녹음 제출·교체

`PUT /assignments/{assignmentId}/parent-recording`

헤더:

```text
Content-Type: multipart/form-data
Idempotency-Key: 5e8ea171-903f-49e9-b5c0-b39f96eb31e8
```

form-data:

```text
audioFile: answer.m4a
```

응답 `202 Accepted`:

```json
{
  "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
  "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
  "submissionStatus": "SUBMITTED",
  "processingStatus": "UPLOADED",
  "submittedAt": "2026-09-24T09:35:00+09:00",
  "pollingUrl": "/api/v1/recordings/rec_01J8M96KKXMV5XMXY6KGJ05Q6D"
}
```

공개 전 재녹음은 새 파일로 교체하고 같은 assignment에는 활성 Recording 하나만
유지한다. 기존 파일 삭제는 새 파일 저장 성공 뒤 수행한다.

### 5.6 녹음 처리 상태 — `GET /recordings/{recordingId}`

처리 중 응답 `200 OK`:

```json
{
  "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
  "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
  "processingStatus": "LLM_PROCESSING",
  "sttText": "어릴 때는 동네에서 고무줄 놀이를...",
  "summaryText": null,
  "failedStage": null,
  "failureCode": null,
  "processingNotice": null,
  "updatedAt": "2026-09-24T09:35:15+09:00"
}
```

실패 응답도 조회 자체는 `200 OK`이며 상태로 표현한다.

```json
{
  "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
  "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
  "processingStatus": "FAILED",
  "sttText": null,
  "summaryText": null,
  "failedStage": "STT",
  "failureCode": "AI_PROVIDER_TIMEOUT",
  "processingNotice": "음성 정리는 실패했지만 원본 녹음은 안전하게 저장되었습니다.",
  "updatedAt": "2026-09-24T09:36:00+09:00"
}
```

사용자 재시도는 MVP에서 동일 assignment에 녹음을 다시 `PUT`하는 방식으로
처리한다. 별도 AI-only retry API는 출시 이후 범위다.

### 5.7 자녀 답변 제출·수정

`PUT /assignments/{assignmentId}/child-answer`

요청:

```json
{
  "text": "저는 놀이터에서 숨바꼭질하던 시간이 기억나요."
}
```

- 앞뒤 공백 제거 후 1~1000자
- 공개 전 동일 API 호출은 기존 답변을 수정한다.
- TTS는 저장 후 비동기로 생성하고 실패해도 텍스트 답변 제출은 유지한다.

응답 `200 OK`(신규 생성 시에도 PUT이므로 동일):

```json
{
  "answerId": "ans_01J8M9DDP02MTHJY44YKN3ZE73",
  "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
  "text": "저는 놀이터에서 숨바꼭질하던 시간이 기억나요.",
  "submissionStatus": "SUBMITTED",
  "ttsStatus": "PROCESSING",
  "submittedAt": "2026-09-24T09:40:00+09:00",
  "updatedAt": "2026-09-24T09:40:00+09:00"
}
```

### 5.8 자녀 답변 TTS — `GET /answers/{answerId}/audio`

GET 요청에서는 TTS를 새로 생성하지 않는다. 자녀 답변 제출 시 생성 작업을
시작하고 이 API는 상태와 결과만 조회한다.

응답 `200 OK`:

```json
{
  "answerId": "ans_01J8M9DDP02MTHJY44YKN3ZE73",
  "ttsStatus": "READY",
  "audioUrl": "https://signed.example.com/tts/ans_123.mp3?expires=...",
  "audioExpiresAt": "2026-09-24T10:45:00+09:00",
  "processingNotice": null
}
```

생성 중에는 `audioUrl`, `audioExpiresAt`이 `null`이다. 실패해도 텍스트는 계속
노출하고 `ttsStatus=FAILED`와 안내 문구를 반환한다.

### 5.9 지난 이야기 — `GET /stories?cursor=&limit=20`

공개된 assignment만 반환한다. 최신순이다.

응답 `200 OK`:

```json
{
  "items": [
    {
      "storyId": "story_01J8MA2SAGKK4FR2PWT67W4TN4",
      "assignmentId": "asg_01J8M90G3M9BT7PRD6X4CN9C0E",
      "assignedDate": "2026-09-24",
      "question": {
        "id": "qst_045",
        "text": "어릴 때 가장 좋아했던 놀이는 무엇이었나요?",
        "category": "CHILDHOOD"
      },
      "parentAnswer": {
        "availability": "AVAILABLE",
        "recordingId": "rec_01J8M96KKXMV5XMXY6KGJ05Q6D",
        "processingStatus": "READY",
        "originalAudioUrl": "https://signed.example.com/rec_123.m4a?expires=...",
        "originalAudioExpiresAt": "2026-09-24T10:50:00+09:00",
        "sttText": "어릴 때는 동네에서 고무줄 놀이를 했지.",
        "summaryText": "어린 시절 동네 친구들과 고무줄 놀이를 즐겼어요.",
        "processingNotice": null
      },
      "parentPhoto": {
        "photoId": "photo_parent_01J8MB1AC0F5K7J4B1S2ZQ8W3R",
        "url": "https://signed.example.com/photos/parent-original.jpg?expires=...",
        "thumbnailUrl": "https://signed.example.com/photos/parent-thumb.webp?expires=...",
        "expiresAt": "2026-09-24T10:50:00+09:00"
      },
      "childAnswer": {
        "availability": "AVAILABLE",
        "answerId": "ans_01J8M9DDP02MTHJY44YKN3ZE73",
        "text": "저는 놀이터에서 숨바꼭질하던 시간이 기억나요.",
        "ttsStatus": "READY"
      },
      "childPhoto": null,
      "revealedAt": "2026-09-24T09:41:00+09:00"
    }
  ],
  "nextCursor": null,
  "hasNext": false
}
```

사진이 없는 역할의 사진 필드는 `null`이다. 사진 조회 권한은 이야기 공개 권한과
같다. signed URL이 만료되면 프론트는 저장된 URL을 재사용하지 않고 이 API를 다시
호출한다.

#### 월별 조회 모드 — `GET /stories?month=2026-11`

- `month` 형식은 `YYYY-MM`이고 기준 시간대는 `Asia/Seoul`이다.
- `month`와 `cursor`·`limit`은 함께 보내지 않는다. 함께 보내면
  `400 VALIDATION_ERROR`를 반환한다.
- 해당 월의 공개된 이야기를 `assignedDate` 오름차순으로 모두 반환한다.
- 응답 구조는 위 목록 응답과 같고 월별 모드에서는 `nextCursor=null`,
  `hasNext=false`다.
- 이야기가 없는 달은 `200 OK`와 빈 `items`를 반환한다.
- 캘린더는 `assignedDate`로 날짜를 표시하고, 날짜 선택 시 같은 item을 상세 카드에
  전달한다. 프론트가 공개 여부를 다시 계산하지 않는다.

### 5.10 본인 사진 첨부·교체 — `PUT /assignments/{assignmentId}/my-photo` — 초안, 미구현

[사진 API 초안](proposals/photo-api.md)을 참고한다. 현재 제공하는 API가 아니다.

### 5.11 본인 사진 삭제 — `DELETE /assignments/{assignmentId}/my-photo` — 초안, 미구현

[사진 API 초안](proposals/photo-api.md)을 참고한다. 현재 제공하는 API가 아니다.

### 5.12 부모 녹음 삭제 — `DELETE /recordings/{recordingId}` — 확정

[API Issue #93](https://github.com/ApptiveDev/hear-your-story/issues/93)에서 개별 삭제와 오늘 삭제 상태 연동을 추적한다.

인증이 필요하다. 아래 nullable 응답은 지난 이야기·월별 조회에 동일하게 적용한다.

녹음을 제출한 부모만 호출할 수 있다. 자녀 답변은 함께 지우지 않으며 자녀 본인이
5.15로 지운다. 성공하면 원본 음성, STT 원문, LLM 정리본과
관련 저장소 객체를 삭제하고 `204 No Content`를 반환한다. 질문, 자녀 답변과 사진은
유지한다.

삭제된 녹음이 포함된 지난 이야기는 `parentAnswer`를 다음처럼 반환한다.

```json
{
  "availability": "DELETED",
  "recordingId": null,
  "processingStatus": null,
  "originalAudioUrl": null,
  "originalAudioExpiresAt": null,
  "sttText": null,
  "summaryText": null,
  "processingNotice": "부모님이 이 음성 기록을 삭제했어요."
}
```

프론트는 삭제된 음성의 재생·재발급을 시도하지 않고 안내 문구만 표시한다. 다른
부모의 녹음 또는 본인 Pair 밖의 녹음은 `403 RESOURCE_ACCESS_DENIED`다.

이미 삭제됐거나 없는 녹음은 `404 RECORDING_NOT_FOUND`다. 연결이 해제된 과거 Pair의
기록도 작성자 본인은 삭제할 수 있다. DB의 개인 데이터는 요청 트랜잭션에서 비우고,
파일은 같은 트랜잭션에서 등록한 영속 작업 큐로 삭제한다. 실패·서버 재시작 시
5분 뒤부터 재시도한다. 완료 전 기존 signed URL은 만료 또는 파일 삭제까지 유효할 수 있다.

### 5.13 회원 탈퇴 — `DELETE /users/me` — 확정

[API Issue #75](https://github.com/ApptiveDev/hear-your-story/issues/75)에서 부모·자녀별
삭제 범위, 상대방 기록 보존, 카카오 연결 해제와 비동기 삭제 재시도 기준을 확정했다.

성공하면 인증 사용자의 계정과 본인이 올린 음성·텍스트·사진의 삭제 작업을 시작하고
`202 Accepted`를 반환한다. Pair는 즉시 비활성화하며 상대방이 올린 원본 데이터는
삭제하지 않는다.

```json
{
  "deletionRequestId": "del_01J8MBP6A4Q0RX8C8YB6M4T2YP",
  "status": "PROCESSING",
  "requestedAt": "2026-11-04T15:00:00+09:00"
}
```

- 프론트는 성공 응답을 받은 즉시 local access token과 저장된 사용자 정보를 지우고
  탈퇴 완료 화면으로 이동한다.
- 요청을 수락한 즉시 access token을 더 이상 인정하지 않고 모든 refresh token과
  사용하지 않은 초대 코드를 폐기한다. 탈퇴 처리 중 같은 카카오 계정으로 다시
  로그인하면 `409 ACCOUNT_DELETION_IN_PROGRESS`를 반환한다.
- 카카오 계정과 서비스 앱의 연결 해제를 삭제 작업에 포함한다. 연결 해제나 저장소
  삭제가 일시적으로 실패하면 백엔드가 자동 재시도하며 계정 접근은 복구하지 않는다.
- 부모가 탈퇴하면 부모가 올린 원본 녹음, STT 원문, LLM 정리본을 삭제한다. 자녀가
  탈퇴하면 자녀가 작성한 텍스트 답과 해당 답에서 생성한 TTS 파일을 삭제한다.
  상대방이 작성한 원본 데이터는 삭제하지 않는다.
- Pair는 즉시 비활성화한다. 상대방은 다시 페어링할 수 있으며, 비활성화된 Pair의
  공개 완료 이야기도 지난 이야기·월별 목록에서 계속 조회할 수 있다.
- 상대방 화면에는 탈퇴한 사용자의 답변을 `DELETED` 상태로 표시하고 재생·다운로드
  버튼을 노출하지 않는다. 부모 답변은
  `processingNotice="부모님이 탈퇴하여 음성 기록이 삭제되었어요."`를 반환한다.
  자녀 답변은 아래처럼 반환하며 프론트는
  `자녀가 탈퇴하여 답변 기록이 삭제되었어요.`를 표시한다.

```json
{
  "availability": "DELETED",
  "answerId": null,
  "text": null,
  "ttsStatus": null
}
```

- 삭제된 부모·자녀 답변의 식별자, 음성 URL, 텍스트와 AI 결과는 `null`로 반환한다.
  질문과 상대방이 작성한 답변은 유지한다.
- 백업을 포함한 실제 삭제 완료 기한은 개인정보 처리방침에서 관리한다. API 응답은
  완료 시각을 보장하지 않는다.
- 이미 탈퇴 처리 중인 사용자의 재요청은 `409 ACCOUNT_DELETION_IN_PROGRESS`다.

### 5.14 카카오 로그인·토큰 갱신·기록 복구 — 확정

#### 로그인 확인값 발급 — `POST /auth/kakao/challenges`

[API Issue #113](https://github.com/ApptiveDev/hear-your-story/issues/113)의 앱 nonce 보강이다.
인증 없이 빈 본문으로 호출한다. 응답은 `200 OK`, `Cache-Control: no-store`다.

```json
{
  "challengeId": "lch_random_identifier",
  "nonce": "AAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAAA",
  "expiresAt": "2026-11-29T10:05:00+09:00"
}
```

- 서버가 256비트 난수 nonce를 발급한다. 유효기간은 발급부터 5분이며 DB에는 해시만 보관한다.
- 앱은 각 로그인 시 새 값을 받고 카카오톡·카카오계정·계정 선택·계정 로그인 대체 경로에 동일한 nonce를 전달한다.
- nonce를 앱 저장소·분석 도구·로그에 기록하지 않는다. 앱의 실패/취소 후 재시도는 새 확인값으로 시작한다.
- 서버 재시작·다중 인스턴스에도 유효기간 내 사용 가능하며, DB에서 원자적으로 한 번만 소비한다. 만료 행은 주기적으로 정리한다.

#### 카카오 로그인 — `POST /auth/kakao`

인증 없이 호출한다. Flutter 앱이 Kakao SDK에서 받은 OpenID Connect ID token을
전달한다. `deviceId`, 카카오 access token, 이메일과 프로필은 전달하지 않는다.

요청:

```json
{
  "idToken": "kakao-oidc-id-token",
  "challengeId": "lch_random_identifier"
}
```

이미 가입한 카카오 계정의 응답 `200 OK`:

```json
{
  "authStatus": "AUTHENTICATED",
  "user": {
    "id": "usr_01J8M8A9G39WJMB5KVX46DP3FQ",
    "name": "김영희",
    "role": "PARENT",
    "pairingStatus": "PAIRED",
    "partnerName": "김민지"
  },
  "accessToken": "access-token",
  "refreshToken": "opaque-refresh-token",
  "tokenType": "Bearer",
  "expiresAt": "2026-11-14T09:30:00+09:00"
}
```

처음 로그인한 카카오 계정의 응답 `200 OK`:

```json
{
  "authStatus": "REGISTRATION_REQUIRED",
  "registrationToken": "short-lived-registration-token",
  "registrationTokenExpiresAt": "2026-11-14T09:10:00+09:00"
}
```

서버는 ID token의 서명·발급자·앱 키·시간을 먼저 검증하고, 검증된 토큰 안의 `nonce`가
해당 challengeId로 발급한 값과 일치하는지 확인한다. 앱이 보낸 nonce끼리 비교하지 않는다.
ID token 검증 실패 또는 nonce 누락·불일치·만료·이미 사용했거나 없는 challenge이면
`401 KAKAO_ID_TOKEN_INVALID`를 반환한다. 로그에 ID token이나 카카오 `sub`를
남기지 않는다. challengeId 누락·공백·40자 초과는 `400 VALIDATION_ERROR`다.
확인값 없이 로그인하는 구버전 앱은 거부한다. 프론트·백엔드를 함께 배포해야 한다.
로그인 401에 기존 서비스 토큰을 붙이거나 refresh 후 같은 요청을 자동 재전송하지 않는다.
응답 형식, 기존 access·refresh 세션 및 가입용 토큰 정책은 유지한다.

#### access token 갱신 — `POST /auth/refresh`

인증 없이 호출한다.

요청:

```json
{
  "refreshToken": "opaque-refresh-token"
}
```

응답 `200 OK`:

```json
{
  "accessToken": "new-access-token",
  "refreshToken": "rotated-refresh-token",
  "tokenType": "Bearer",
  "expiresAt": "2026-11-14T10:00:00+09:00"
}
```

성공하면 요청에 사용한 refresh token은 즉시 폐기한다. 만료·위조·폐기된 token은
`401 REFRESH_TOKEN_INVALID`를 반환하며, 프론트는 로컬 세션을 지우고 카카오 로그인
화면으로 이동한다.

#### 현재 사용자 복구 — `GET /users/me`

access token이 필요하다. 응답 `200 OK`:

```json
{
  "id": "usr_01J8M8A9G39WJMB5KVX46DP3FQ",
  "name": "김영희",
  "role": "PARENT",
  "pairingStatus": "PAIRED",
  "partnerName": "김민지"
}
```

`partnerName`은 현재 활성 Pair의 상대가 서비스에 등록한 이름이다. 카카오 프로필
이름이 아니다. 연결 전·상대 탈퇴·연결 해제로 `UNPAIRED`이면 `null`이며, 과거 Pair의
상대 이름은 반환하지 않는다. 상대가 이름을 바꾸면 다음 조회부터 반영된다.
`POST /users`, `POST /auth/kakao`의 `user`와 `PATCH /users/me` 응답도 같은 형식이다.
프론트는 MY 화면에 들어올 때마다 이 API로 사용자 정보를 갱신하고, 이름이 없으면
(구버전 서버·오프라인) 역할 기반 문구를 보여준다.

기기 변경 후에도 같은 카카오 계정으로 로그인하면 동일한 User의 새 서비스 token을
발급하므로 Pair와 이야기를 기존 endpoint에서 그대로 조회한다.

#### 로그아웃 — `POST /auth/logout`

access token 없이 호출한다. 요청:

```json
{
  "refreshToken": "opaque-refresh-token"
}
```

해당 refresh token을 폐기하고 `204 No Content`를 반환한다. 이미 만료·폐기된 token도
동일하게 `204`로 처리한다. 프론트는 응답 성공 여부와 관계없이 로컬 서비스 token을
지우고 Kakao SDK 로그아웃을 수행한다.

### 5.15 자녀 답변 삭제 — `DELETE /answers/{answerId}` — 확정

인증과 본인 소유권이 필요하며, 과거 Pair 기록도 작성자 본인은 삭제할 수 있다.
파일 삭제·재시도 방식은 5.12와 동일하다.

답변을 작성한 자녀만 호출할 수 있다. 성공하면 답변 텍스트와 해당 답변의 TTS 음성
파일 등 관련 저장소 객체를 삭제하고 `204 No Content`를 반환한다. 질문, 부모 녹음과
사진은 유지한다.

삭제된 답변이 포함된 지난 이야기는 `childAnswer`를 다음처럼 반환한다.

```json
{
  "availability": "DELETED",
  "answerId": null,
  "text": null,
  "ttsStatus": null
}
```

- 부모 화면은 삭제된 답변의 TTS 상태·재생 URL을 요청하지 않고 안내 문구만 표시한다.
- 다른 자녀의 답변 또는 본인 Pair 밖의 답변은 `403 RESOURCE_ACCESS_DENIED`다.
- 이미 삭제됐거나 없는 답변은 `404 ANSWER_NOT_FOUND`다.
- 삭제한 날의 답은 다시 작성·수정할 수 없다 (`409 ANSWER_LOCKED`). 부모 녹음도 동일하다.
- 삭제는 제출 이력을 유지한다. 질문·상대 답변·공개 여부와 목록의 정렬·페이지네이션은 유지한다.
- 삭제 후 TTS URL 조회는 `404 ANSWER_NOT_FOUND`, 녹음 상태 조회는 `404 RECORDING_NOT_FOUND`다.

#### 삭제 후 오늘 질문 응답

오늘의 `parentSubmissionStatus`·`childSubmissionStatus`는 삭제 후에도 `SUBMITTED`다.
`myAnswer` 또는 공개된 `partnerAnswer`가 삭제됐으면 아래 응답을 사용한다. 공개 전에는
상대 답변을 계속 숨긴다. 기존 `VOICE`·`TEXT` 응답은 그대로 유지한다.

```json
{
  "type": "DELETED",
  "availability": "DELETED",
  "message": "삭제된 답이에요."
}
```

부모 녹음의 message는 `부모님이 이 음성 기록을 삭제했어요.`다. 프론트는 재작성·수정·
음성 재생·처리 상태 폴링을 노출하지 않는다. `type=DELETED`는 답변 원문과 음성 ID를 포함하지 않는다.

### 5.16 내 이름 변경 — `PATCH /users/me` — 확정

[API Issue #96](https://github.com/ApptiveDev/hear-your-story/issues/96)에서 요청·응답과
프론트 연동 영향을 관리한다.

access token이 필요하다. 부모와 자녀 모두 본인의 이름만 변경할 수 있다. 이름은 가족
연결과 지난 이야기에서 사용자에게 표시되는 값이며 카카오 계정의 프로필명은 변경하지
않는다.

요청:

```json
{
  "name": "새 이름"
}
```

- 앞뒤 공백을 제거한 뒤 1자 이상 10자 이하여야 한다.
- 빈 문자열, 공백만 있는 값, 10자를 초과한 값은 `400 VALIDATION_ERROR`다.
- 현재 이름과 동일한 값을 보내도 성공하며 별도 오류를 반환하지 않는다.

응답 `200 OK`:

```json
{
  "id": "usr_01J8M8A9G39WJMB5KVX46DP3FQ",
  "name": "새 이름",
  "role": "PARENT",
  "pairingStatus": "PAIRED",
  "partnerName": "김민지"
}
```

응답 형식은 `GET /users/me`와 동일하다. 프론트는 성공 응답으로 로컬 사용자 정보를
갱신해 MY 화면과 홈에 새 이름이 즉시 표시되게 한다.

### 5.17 앱 밖 웹 계정 삭제 — 구현 계약, 기본 비활성화

앱의 `DELETE /api/v1/users/me` JSON 계약은 유지한다. 아래는 Flutter에서 호출하지 않는
브라우저 전용 HTML 계약이며 `/api/v1` 접두어가 없다.
[API Issue #105](https://github.com/ApptiveDev/hear-your-story/issues/105)에 구현 배경을 기록했다.
활성화·실환경 검증은 [웹 계정 삭제 운영 절차](account-deletion-operations.md)를 따른다. 코드 검토·자동 검증과 실제 운영 활성화를 구분한다.
카카오 콘솔·서버 설정과 실계정 QA를 마친 환경에서만 활성화한다.

| 경로 | 인증·동작 | 응답 |
|---|---|---|
| `GET /account-deletion` | 공개. 삭제 범위·방법 안내만 제공 | `200 text/html; charset=UTF-8` |
| `GET /oauth2/authorization/kakao-deletion` | 공개. 세션에 일회성 state·nonce 저장 후 카카오 본인 확인 시작 | `302` 카카오 인증 주소 |
| `GET /login/oauth2/code/kakao-deletion` | code 교환, 서명·iss·aud·시간·state·nonce 검증. 신규 가입·삭제·서비스 JWT 발급 없음 | 성공 `302 /account-deletion/confirm`, 실패 `302 /account-deletion/error` |
| `GET /account-deletion/confirm` | 10분 이내 검증된 세션으로 기존 활성 계정 조회. 표시한 user ID는 세션에 저장 | `200` HTML 계정·삭제 범위·동의 폼 |
| `POST /account-deletion/confirm` | 같은 세션 + CSRF + form의 `confirm=yes`. 표시 계정과 현재 카카오 계정의 user ID 재검증 | `202` HTML 접수 안내 |
| `POST /account-deletion/cancel` | 세션 + CSRF. 세션만 폐기하고 계정 유지 | `200` HTML |
| `GET /account-deletion/error` | 공개. 상세 인증 정보 없는 재시도 안내 | `401` HTML |

- 인증 전 보호 경로는 삭제 안내 페이지로 이동하며 CSRF 누락·오류는 `403`이다.
- 본인 확인 만료·표시 계정 불일치는 `401`, 가입 계정 없음은 `404`, 이미 삭제 처리 중이면
  `409`, 동의 누락은 `400` HTML로 안내한다. POST confirm은 `application/x-www-form-urlencoded`다.
- 요청자가 user ID·이메일로 삭제 대상을 선택할 수 없다. 검증한 카카오 `sub`로만 찾는다.
  앱과 **동일한 카카오 Developers 앱**의 REST API 키를 쓴다.
- GET·로그인만으로 삭제하지 않는다. 확정 후 기존 5.13의 삭제 서비스·영속 큐를 재사용한다.
  부모·자녀 삭제 범위와 상대 기록 보존은 동일하다. 확정 시 웹 세션을 폐기한다.
- `202`는 요청 수락이며 R2 삭제·카카오 연결 해제 완료가 아니다. 기존 작업이 완료·재시도를 관리한다.
- 토큰은 인증 중에만 사용하고 세션·DB에 보관하지 않는다. 세션에는 검증된 식별자·확인 시각·
  표시 계정을 일시 보관하며 웹 세션으로 모바일 API를 인증할 수 없다.
- 쿠키는 Secure·HttpOnly·SameSite=Lax, URL 세션 ID 금지. 고정 HTTPS 콜백만 허용하고
  기능은 기본 비활성화다. HTML은 no-store·no-referrer·프레임 삽입 차단이다.
- HTML 전용이므로 기존 Flutter DTO·모델·Mock 변경은 없다. 웹 전용 인증·CSRF·계정 구분·
  삭제·취소·만료·오류 테스트로 검증한다.

<a id="518-독립-알림-수신기--운영용-추가-구현안"></a>

### 5.18 독립 알림 수신기 — 구현된 운영 인터페이스

[API Issue #126](https://github.com/ApptiveDev/hear-your-story/issues/126)에서 관리한다.
별도 서비스이며 `/api/v1` 접두어가 없다. 코드 구현과 환경별 설정·실제 전달 검증은 구분한다.
기존 백엔드 응답과 Flutter DTO·모델·Mock은 변경하지 않는다.
실행·환경변수·배포는 [수신기 안내](../alert-receiver/README.md)를 따른다.

#### `POST /webhooks/sentry`

Content-Type은 `application/json`이다. Sentry Internal Integration의 Client Secret으로
원본 바이트에 대한 HMAC-SHA256을 계산해 `Sentry-Hook-Signature`와 비교한다.
`Sentry-Hook-Resource=event_alert`, `action=triggered`만 처리한다.
서명이 없는 legacy Webhook Plugin은 지원하지 않는다. 본문은 최대 1MiB다.

입력 예시(실제 식별자·비밀값 아님):

```json
{
  "action": "triggered",
  "data": {
    "event": {
      "project": 123,
      "event_id": "aaaaaaaaaaaaaaaaaaaaaaaaaaaaaaaa",
      "issue_id": "456",
      "tags": [
        ["environment", "staging"], ["stage", "STT"], ["provider", "OPENAI"],
        ["operation", "STT"], ["httpStatus", "401"], ["reason", "AUTHENTICATION_FAILED"]
      ]
    }
  }
}
```

`project`는 설정한 숫자 project ID와 같아야 한다. `event_id`는 32자리 hex,
`issue_id`는 1~30자리 숫자다. `tags`는 key/value 쌍 배열 또는 객체를 지원한다.
배열의 중복 key·잘못된 쌍은 거부한다. 환경은 설정한 staging/production만 받는다.
태그에 environment가 없으면 event.environment를 사용한다. 원문·요청·사용자·예외 메시지와
임의 URL은 무시하고 허용된 분류만 저장·전송한다.

응답은 업무 API의 공통 에러 형식 대신 아래 고정 status 객체를 쓴다.

| HTTP | 응답 status | 의미 |
|---|---|---|
| 202 | `queued` | 안전한 메시지를 저장함. Discord 전송 완료를 의미하지 않음 |
| 202 | `duplicate` | 같은 project+event ID가 이미 존재 |
| 200 | `ignored` | 다른 resource/action/project/environment |
| 400 | `invalid_payload`, `invalid_length` | 잘못된 JSON·식별자·태그·길이 |
| 401 | `invalid_signature` | 서명 누락·불일치 |
| 404 | `not_found` | 없는 경로 |
| 405 | `method_not_allowed` | webhook에 POST 이외 요청 |
| 411 | `length_required` | Content-Length 없음 |
| 413 | `too_large` | 본문 한도 초과 |
| 415 | `unsupported_media_type` | JSON 이외 Content-Type |
| 503 | `unavailable` | 저장 실패·큐 포화·전송 worker 사용 불가 |

예: `202 Accepted`는 `{"status":"queued"}`다. 실패 응답에 원문·비밀값을 넣지 않는다.
외부 Discord 전송은 별도 worker가 최대 5회 시도하며 429의 Retry-After를 반영한다.
중복 차단은 7일 보관 기간 내에 적용된다. 전송 확인 응답 유실·프로세스 중단에 따른
중복 메시지는 가능하므로 exactly-once 전송을 보장하지 않는다.

#### `GET /health`

인증 없이 수신기 DB·worker를 점검한다. 정상은 `200 {"status":"UP"}`,
비정상은 `503 {"status":"DOWN"}`이다. Discord 연결 상태·개별 메시지 전달 완료 점검이 아니다.

## 6. 프론트 Mock 안내

실제 Mock 파일 목록과 실행 전환 방법은 [프론트엔드 문서](../frontend/README.md#mock-데이터)를 따른다.
현재 계약에 맞는 예시 JSON은 이 문서의 각 endpoint 상세 절에서 확인한다.
미구현 기능의 예시를 실행 가능한 Mock이나 현재 API로 취급하지 않는다.

## 7. 별도 확정 또는 출시 이후 범위

- 기존 `deviceId` 개발 계정과 카카오 계정의 자동 병합
- 여러 소셜 로그인 제공자를 한 User에 연결하는 기능
- FCM·웹소켓 처리 완료 알림
- AI-only 재처리 API와 운영자 콘솔
- Presigned URL을 이용한 앱→R2 직접 업로드
- 여러 부모·자녀를 묶는 가족 그룹
- 댓글·좋아요·공개 소셜 피드
- 질문 관리자 화면과 실시간 질문 TTS 생성

## 8. 변경 이력

| 날짜 | 버전 | 변경 내용 |
|---|---|---|
| 2026-12-29 | 모바일 푸시 알림 초안 | #133/#134 설정·토큰 API, DB 대기열 발송·재시도 및 프론트 통합. 질문 부재 시 계획·발송 제외 보완. 담당자 확인·실기기 QA 전 |
| 2026-12-13 | 운영 알림 수신기 추가 구현안 | #126: 독립 Sentry 서명 검증·안전한 Discord 메시지 변환·outbox·상태 경로 추가. 담당자 확인·실환경 연결 전 |
| 2026-12-12 | 운영 readiness 추가 구현안 | #122: Actuator readiness에 요청 수신 상태·DB 검사 추가, 상태만 공개, 기존 모바일 계약 유지. 담당자 확인·Railway 적용 전 |
| 2026-11-29 | v0.11 | #108/#109 가입 연령 확인 프론트·백엔드 연동 확정, #105/#107 웹 탈퇴 HTML 구현 계약·기본 비활성화 및 활성화 전 QA 구분 |
| 2026-11-28 | v0.7 웹 추가 구현안 | 앱 밖 카카오 본인 확인·명시적 삭제 HTML 경로 추가. 모바일 JSON 유지, 담당자 확인·실환경 QA 전 |
| 2026-11-28 | v0.8 가입 연령 추가 구현안 | #108: 가입 요청의 만 14세 이상 필수 자기 확인 추가. 미확인 가입 서버 거절, 프론트 동기화·담당자 확인 전 |
| 2026-09-24 | v0 | MVP API 분리, 공통 규칙·전체 요청/응답·Mock 계약 확정 |
| 2026-09-28 | v0 | 공통 오류 표와 `POST /pairs/join` 실패 응답에 `INVITE_CODE_NOT_FOUND`, `INVITE_CODE_EXPIRED`, `PAIR_NOT_FOUND`, `TODAY_ASSIGNMENT_NOT_FOUND` 추가 (백엔드 구현과 맞춤) |
| 2026-11-04 | v0.1 | 월별 지난 이야기, 사진 첨부·삭제, 녹음 삭제, 회원 탈퇴, 재로그인·기록 복구 요구사항을 미구현 초안으로 추가 |
| 2026-11-07 | v0.2 | 월별 지난 이야기 조회 계약 확정 및 백엔드 구현 반영 |
| 2026-11-11 | v0.3 | 개발 회의 결정(부모·자녀 각자 본인 답만 개별 삭제)을 반영해 자녀 답변 삭제 `DELETE /answers/{answerId}`와 `ANSWER_NOT_FOUND`를 초안으로 추가 |
| 2026-11-14 | v0.4 | Issue #73 결정에 따라 카카오 OIDC 로그인, 가입용 token, access·refresh token 갱신, 로그아웃, `GET /users/me` 계약 확정 |
| 2026-11-14 | v0.5 | 부모·자녀 회원 탈퇴 정책, 카카오 연결 해제, Pair 비활성화와 작성자별 데이터 삭제 계약 확정 |
| 2026-11-22 | v0.6 | 부모 녹음·자녀 답변 개별 삭제 구현, 파일 삭제 영속 큐, 오늘 답변 DELETED 응답과 삭제 후 재작성 차단 확정 |
| 2026-11-22 | v0.7 | 본인 이름 변경 `PATCH /users/me`, 1~10자 검증과 갱신된 사용자 응답 계약 확정 |
| 2026-11-27 | v0.8 | 사용자 응답(`GET`·`PATCH /users/me`, `POST /users`, `POST /auth/kakao`)에 현재 연결된 상대 이름 `partnerName`(nullable) 추가 |
| 2026-11-29 | v0.9 | Issue #111: 페어링일 기준 순차 질문의 단계별 활성화와 오늘·지난 이야기의 역할별 question.text, 자녀 안내 음성 제한 명시 |
| 2026-11-29 | v0.10 | Issue #113: 앱 카카오 로그인 challenge 발급 및 필수 challengeId, 서버 nonce 대조·만료·일회 사용 검증 추가 |

| 2026-12-15 | 문서 정리 | 누락된 API 목록·모바일/운영 구분·문서 탐색 정리. 기존 계약 변경 없음 |
