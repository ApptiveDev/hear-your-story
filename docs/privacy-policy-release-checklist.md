# 개인정보 처리방침 출시 확인

확인일: 2026-11-29. 앱 원문은 `frontend/lib/features/account/domain/legal_documents.dart`에서 관리한다.
공개 웹은 같은 원문으로 생성한다. 이 문서는 확인 근거와 운영 후속 작업을 기록하며 공개 방침을 대신하지 않는다.

## 확정하여 반영한 운영 구성

- 운영 주체: 들려줘요 운영팀. 대표·개인정보 보호책임자: 제수지.
- 공개 연락처: jesuji030502@naver.com (운영자 확인).
- 첫 출시 예정일 기준 방침 시행일: 2026-11-30. 일정이 달라지면 앱·웹을 함께 갱신한다.
- Railway 운영 서버·DB: 싱가포르. 운영팀이 별도로 생성·보관하는 DB 백업 없음(운영자 확인).
- R2 운영 저장소: 미국 관할(`us`)로 새 버킷 생성. 운영자가 `.us.r2.cloudflarestorage.com` 주소를 확인했고
  PR #115 배포 후 새 버킷 녹음 저장과 PR #116 배포 후 처리 결과까지 확인했다.
  이전 개발 버킷의 APAC 위치 힌트를 운영 구성으로 적지 않는다.
- OpenAI Project Residency: Global 유지(운영자 결정). 미국을 포함한 해외 처리 가능성을 고지한다.
  특정 국가에만 저장·처리되거나 프로젝트의 실제 처리 국가 전체가 확인됐다고 표시하지 않는다.
- OpenAI Sharing 세 항목 Disabled(사용자 제공 화면). 모델 개선·학습용 자발적 공유 미사용.
  ZDR/MAM 승인을 뜻하지 않는다.
- STT는 `/audio/transcriptions`, 원문 문장 선택은 `/responses`에 `store=false`, TTS는 `/audio/speech`.
  한 문장 이하의 원문은 LLM 정리 요청을 생략한다. 질문·별도 이름·카카오 식별값을 LLM에 추가 전송한다고 적지 않는다.
- 가입 대상은 만 14세 이상. #109에서 기본 미체크·카카오 호출 전 필수 확인·실제 Boolean 전송·서버 거절·Mock·테스트를 함께 병합했다.
  실명·생년월일을 통한 연령 인증 기능이라고 표시하지 않는다. 운영자는 실기기의 확인 화면 표시를 확인했다.
- DB 답변 제거와 R2·카카오 비동기 삭제를 구분한다. 삭제에 실패하면 재시도하며 외부 사본까지 즉시 완전 삭제한다고 약속하지 않는다.
- 사진은 현재 미구현이므로 수집·탈퇴 항목에 넣지 않는다.

## 공개 방침의 업체별 고지

- [x] Railway Corporation, privacy@railway.com, 싱가포르 서버·DB, 항목·목적·시기·방법·보관/삭제·거부 방법.
  업체 운영·서비스 이용정보의 처리가 싱가포르에만 한정된다는 보장은 하지 않는다.
- [x] Cloudflare, Inc., privacyquestions@cloudflare.com, 미국 관할 객체 저장, 음성·파일 기본 정보,
  저장/재생 목적·전송 시점·암호화·보관/삭제·거부 방법.
  요청 인증·전송 처리·운영 기록 전체가 미국에 한정된다고 표시하지 않는다.
- [x] OpenAI OpCo, LLC(한국 운영자의 일반 API 약관 기준), 공식 개인정보 문의 포털·dpo@openai.com,
  Global 해외 처리 가능성·원문 음성/글·목적·시점·방법·기능별 보관·거부 방법.
- [x] STT는 기본 악용 방지 로그·처리 상태 보관 None, 정리/TTS는 기본 악용 방지 로그 최대 30일과 법적·보안 예외를 구분.
  `store=false`가 악용 방지 로그를 없애거나 ZDR를 활성화한다고 적지 않는다.
- [x] 운영팀 연락처, 본인 답변 삭제·탈퇴·처리정지, 상대 기록 보존, 지연 문의 경로를 안내.

## 출시 제출 시 운영자가 완료할 작업

### 푸시 알림 활성화 전 추가 확인 (2026-12-29, 미완료)

- [ ] Firebase 프로젝트·실제 계약 및 처리 지역·문의 경로·보관 정책을 운영자가 확인한다.
  기존 Railway·OpenAI 처리 국가를 Firebase에 그대로 적용하지 않는다.
- [ ] FCM 기기 토큰, 사용자 연결, 알림 선택값·시각, 발송 메타데이터의 목적·전송 시점·보관 및
  삭제·거부 방법을 앱 원문과 공개 웹에 반영한다. 토큰은 로그아웃 해제·탈퇴·무효 확인 시 삭제,
  발송 메타데이터는 활성 worker가 7일보다 오래된 날짜를 정리한다는 실제 동작과 맞춘다.
- [ ] Google(Firebase)에 전달되는 고정 알림·기기 토큰과 기기 관련 처리 항목을 확인한다.
  알림에 질문·답변·가족 이름을 넣는다고 쓰지 않는다. FCM 측 처리·보관을 서버 DB의
  삭제 시점과 동일하다고 단정하지 않는다.
- [ ] Google Play 데이터 보안·ONEconsole 수집 이용 안내와 OS 알림 권한 설명을 갱신하고,
  알림 끄기·로그아웃·탈퇴 및 실기기 QA를 완료한 뒤 운영 플래그를 켠다.

### 기존 출시 확인

- [ ] 최신 코드로 정식 서명 앱 빌드. 운영 API, 실서비스 로그인, SUPPORT_CONTACT 이메일을 적용.
- [ ] 실기기에서 미체크 차단·문서 보기·체크 후 부모/자녀 신규 가입·로그아웃 후 초기화 확인.
- [ ] 운영 버킷의 Data Access Logs·lifecycle·lock·local uploads 설정 확인.
  사용하지 않았다고 추정하거나 미완료 업로드 중단 7일을 음성 보관기간으로 대입하지 않는다.
- [ ] 파일 삭제 실패·카카오 연결 해제 실패 작업과 개인정보 문의 메일을 운영자가 확인하고 원인을 해결·완료 안내하는 절차 실행.
  담당자는 제수지이며 근거 없는 24시간/7일 완전 삭제 보장은 공개하지 않는다.
- [ ] 로그인 없이 열리는 공개 HTTPS 개인정보 처리방침·삭제 안내 페이지 게시와 스토어 URL 등록.
- [ ] 웹 탈퇴를 활성화할 경우 같은 카카오 앱의 REST 키·OIDC·고정 HTTPS 콜백 설정 및 부모/자녀 실제 삭제 QA.
  기능이 비활성이면 사이트에 실제 본인 확인·삭제 버튼이 동작한다고 안내하지 않는다.
- [ ] ONEconsole의 수집·이용 항목·대상 연령·IARC 등급 설문·개발자 정보와 앱/방침 일치 확인.
- [ ] 국외 이전의 적용 근거와 필요한 고지·동의 절차 점검. 일반 개인정보 동의 체크가 별도 국외 이전 동의를 자동 대체한다고 판단하지 않는다.

## 지원 문의 회신 후 보완할 범위

- OpenAI 케이스 #21281068: 실제 처리·재위탁 국가 범위와 개별 계약 적용 여부.
- Cloudflare: 객체 저장 관할과 별개인 요청 처리·운영 로그·재수탁자의 범위 및 내부 사본 보관/파기 조건.
- Railway: 업체 운영·서비스 이용정보·내부 복구 사본·재수탁자 조건.
- 추후 백업 도입 시 보관기간·파기·복원 시 삭제 재반영 절차를 정하고 앱·웹을 함께 갱신.

현재 확인된 사실대로 문구와 코드를 통합한다. 업체 지원 회신 대기와 공개 URL·스토어 설정은 코드 병합만으로 완료되지 않는다.

## 공식 근거

- [Cloudflare R2 저장 위치](https://developers.cloudflare.com/r2/reference/data-location/): 미국 관할 객체 저장과 Location Hint를 구분.
- [Cloudflare DPA](https://www.cloudflare.com/cloudflare-customer-dpa/): Self-Serve 계약 포함 수신 법인 Cloudflare, Inc.
- [Cloudflare 개인정보 처리방침](https://www.cloudflare.com/privacypolicy/): 일반 개인정보 문의 privacyquestions@cloudflare.com, 정보주체 권리 요청 sar@cloudflare.com.
- [R2 보안](https://developers.cloudflare.com/r2/reference/data-security/), [삭제](https://developers.cloudflare.com/r2/objects/delete-objects/), [접근 로그](https://developers.cloudflare.com/r2/buckets/data-access-logs/).
- [Railway DPA](https://railway.com/legal/dpa), [개인정보 처리방침](https://railway.com/legal/privacy).
- [OpenAI API 데이터 관리](https://developers.openai.com/api/docs/guides/your-data), [지역 설정](https://developers.openai.com/api/docs/guides/data-residency), [Services Agreement](https://openai.com/policies/services-agreement/), [연락처](https://openai.com/policies/privacy-policy/).
- [원스토어 검증 가이드](https://onestore-dev.gitbook.io/dev/docs/review/one-store-review-guideline), [Google Play 사용자 데이터](https://support.google.com/googleplay/android-developer/answer/10144311?hl=ko).
- [개인정보 보호법](https://www.law.go.kr/lsInfoP.do?ancYnChk=0&lsId=011357): 제22조의2·제28조의8·제30조.

공개 문서·사용자 확인·코드 검증으로 확인한 범위를 기록하며 법적 적합성이나 스토어 승인을 보장하지 않는다.

## 웹 탈퇴 코드 통합

#107의 OIDC 본인 확인·명시적 CSRF 삭제 폼·기존 삭제 큐 연결을 통합한다. 기능은 기본 비활성화이며 카카오 콘솔·서버 키·고정 콜백·실계정 QA와 공개 링크 연결은 운영 후속 작업이다.
