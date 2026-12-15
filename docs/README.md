# 개발·운영 문서 안내

서비스 소개와 실행은 [루트 README](../README.md), 현재 요청·응답의 단일 기준은
[API 계약](api-contract.md)에서 확인한다. 구현 완료와 운영 배포·실기기 검증 완료는 구분한다.

## 처음 방문했다면

1. [주요 기술적 결정](engineering-decisions.md): 해결한 문제, 선택 이유, 검증과 한계
2. [API 계약](api-contract.md#4-확정-api-목록): API 목록 → 공통 규칙 → 필요한 endpoint 상세
3. [QA 기준](release-qa.md): Mock·자동 테스트·실기기 검증을 구분하는 방법

## 개발과 운영

| 문서 | 사용 목적 | 상태를 읽는 방법 |
|---|---|---|
| [API 계약](api-contract.md) | 인증·권한·요청·응답·오류·상태 | 모바일과 운영 인터페이스 구분. 환경 활성화는 별도 |
| [카카오 nonce 보강](mobile-login-nonce-rollout.md) | 로그인 재전송 방지 설계와 앱·서버 전환 | 실기기 체크리스트는 완료 근거가 있을 때만 갱신 |
| [순차 질문 전환](question-sequence-rollout.md) | 날짜 기준·기존 기록 보존·단계별 활성화 | 테스트 개수는 작성 당시 결과. 현재 CI 결과와 구분 |
| [웹 계정 삭제 운영](account-deletion-operations.md) | 활성화·삭제 지연 확인·실환경 QA | 코드 병합만으로 운영 활성화 완료가 아님 |
| [개인정보 처리방침 확인](privacy-policy-release-checklist.md) | 고지 근거와 운영 후속 작업 | 공개 방침 원문은 문서가 안내하는 앱 파일에서 관리 |
| [출시 QA](release-qa.md) | 시나리오·결과 기록 양식 | NOT_RUN·BLOCKED·PASS·FAIL을 관찰 결과로 구분 |

구체적인 실행·환경변수는 [백엔드](../backend/README.md), [Flutter](../frontend/README.md),
[알림 수신기](../alert-receiver/README.md)의 README를 따른다.

## 제안과 이력

- [사진 API 제안](proposals/photo-api.md): 미구현. 현재 API로 사용하지 않는다.
- [상대 이름 추가 제안 이력](archive/partner-name-api-proposal.md): 필드는 현재 계약에 반영됨.
  당시 미확인 담당자 승인·실기기 QA를 완료로 간주하지 않는다.
- [경쟁 서비스 분석](competitor-analysis.md): 기획 당시 조사 자료. 가격·사용자 수·후속 아이디어는
  현재 서비스의 구현이나 성과를 뜻하지 않는다.

기존 링크 유지를 위해 API의 옛 사진 절과 상대 이름 제안의 옛 경로에는 안내를 남긴다.
