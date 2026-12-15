# 주요 기술적 결정

서비스와 실행 방법은 [루트 README](../README.md), API 필드와 상태 규칙은
[API 계약](api-contract.md)이 기준이다. 이 문서는 선택 이유·검증·한계를 설명한다.
코드·자동 테스트로 확인한 내용과 실제 운영·기기에서 확인한 결과를 구분한다.

## 1. 녹음 저장과 AI 처리 분리

- **문제:** STT·LLM 응답을 기다리며 업로드 요청을 유지하면 외부 지연·실패가 접수 경험에 영향을 준다.
- **선택:** 원본 저장 후 접수 응답을 반환하고 AI 처리는 비동기로 수행한다. 앱은 상태를 조회한다.
  글 정리는 원문 문장 ID를 선택하게 하고 서버가 원문을 조합한다.
- **검증:** 녹음 처리 테스트에서 STT→LLM 순서, 실패 상태 저장, STT 실패 시 LLM 미호출,
  LLM 실패 시 받아쓰기 보존을 확인한다. 요약 테스트는 문장 선택 검증과 원문 보존을 확인한다.
- **한계:** 원본 보존이 AI 결과의 정확성을 보장하지 않는다. 실제 발화 품질은 별도 QA가 필요하다.

근거: [RecordingProcessor](../backend/src/main/java/com/apptive/backend/domain/recording/service/RecordingProcessor.java),
[요약 구현](../backend/src/main/java/com/apptive/backend/infra/openai/OpenAiStorySummarizer.java),
[처리 테스트](../backend/src/test/java/com/apptive/backend/domain/recording/service/RecordingProcessorTest.java).

## 2. 배포 종료 대기와 미완료 작업 복구

- **문제:** 서버 교체 시 실행 중인 음성 작업이 끊기거나, 이전 작업의 늦은 결과가 새 처리 결과를 덮어쓸 수 있다.
- **선택:** readiness로 앱·DB 준비 상태를 검사하고 executor 종료 대기를 둔다.
  오래된 미완료 작업은 스케줄러로 찾아 처리 버전을 바꿔 복구한다.
- **검증:** 종료·복구 테스트에서 자원 종료 순서, 대기 시간 상한과 이전 처리 버전의 결과 차단을 확인한다.
- **한계:** readiness는 지속적인 장애 감시가 아니다. 이미 FAILED인 작업의 자동 재시도나
  외부 AI 호출 비용의 exactly-once를 보장하지 않는다. 전체 무중단·강제 종료 복구는 실제 배포 조건에서 별도 검증한다.

근거: [운영 설정·검증 범위](../backend/README.md#배포-중-비동기-음성-작업-종료복구),
[복구 테스트](../backend/src/test/java/com/apptive/backend/common/processing/AsyncProcessingRecoveryServiceTest.java).

## 3. 실패 원인과 사용자 응답 분리

- **문제:** 업무상 거절·인증·입력·저장소 실패가 범용 예외에 묶여 타입만으로 처리 책임을 알기 어려웠다.
- **선택:** BusinessException·인증·입력 검증·저장소 예외를 발생 이유별로 분리했다.
  예외 타입은 실패 성격, ErrorCode는 구체적인 이유를 나타내고 응답은 공통 Factory에서 만든다.
  기존 모바일 응답 형식은 유지한다.
- **검증:** 응답 필드·상태·traceId 유지, 요청 거절의 Sentry 미전송, 서버 장애의 1회 전달과 민감정보 미노출을 테스트한다.
- **한계:** ErrorCode에 HTTP 상태가 포함되어 있어 도메인과 HTTP가 완전히 분리된 설계는 아니다.
  ProblemDetail 전환은 응답 계약 변경으로 분리해 판단한다.

근거: [예외 처리기](../backend/src/main/java/com/apptive/backend/common/exception/GlobalExceptionHandler.java),
[응답·진단 회귀 테스트](../backend/src/test/java/com/apptive/backend/common/exception/FailureHandlingTest.java).

## 4. 장애 알림 전달을 독립 서비스로 분리

- **문제:** 외부 서비스 오류의 원인 파악이 필요하고, 중복 수신·Discord 장애·속도 제한에도 알림을 관리해야 한다.
- **선택:** 백엔드에서 허용된 원인 정보만 Sentry에 보내고, 수신기는 HMAC 서명과 대상 환경을 검증한다.
  SQLite outbox에 먼저 저장한 뒤 Discord로 전송하며, 429 대기는 같은 웹훅의 전체 대기열에 적용한다.
- **검증:** 수신기 테스트는 가짜 sender로 서명·중복 억제·재시도·공통 cooldown을 확인한다.
- **한계:** 실제 전달 확인은 Sentry 이벤트→수신기 로그→Discord 카드로 수행한다.
  중복 전달 가능성은 남고, Sentry 플랜·할당량·연동 권한도 전송 경로에 영향을 줄 수 있다.
  LLM 진단이나 서버 자동 재시작·롤백 기능은 없다.

근거: [수신기 구현·테스트·배포 절차](../alert-receiver/README.md).

## 5. 로그인 확인값의 일회 사용

- **문제:** ID token 서명 확인만으로는 이번 로그인 요청에 발급된 토큰인지 확인하기 어렵다.
- **선택:** 서버 challenge와 nonce를 발급하고 서명된 토큰의 nonce를 대조해 DB에서 원자적으로 한 번 소비한다.
- **검증:** 만료·불일치·재사용·동시 소비·해시 저장과 앱의 nonce 전달을 자동 테스트한다.
- **한계:** 로그인 요청 전체 탈취까지 해결하는 것은 아니다. 실제 SDK 경로와 앱·서버 버전 호환성은 별도 확인한다.

근거: [설계 흐름·전환 절차와 실기기 확인 항목](mobile-login-nonce-rollout.md).
