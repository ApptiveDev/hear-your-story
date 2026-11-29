# 개인정보 처리방침 출시 확인

확인일: 2026-11-29. 앱 본문은
`frontend/lib/features/account/domain/legal_documents.dart`에서 관리한다.
이 문서는 확인 근거와 미확정 운영 사실을 기록하며, 공개 처리방침을 대신하지 않는다.
PR #104는 아래 항목을 마칠 때까지 출시 승인용 최종본이 아니다.

## 반영한 사실

- 운영 주체: 들려줘요 운영팀, 대표·개인정보 보호책임자: 제수지.
- 공개 문의 이메일: jesuji030502@naver.com (사용자 확인).
- Railway 운영 서버와 DB 모두 싱가포르이며, 운영팀이 생성·보관하는 별도 백업은 없음(사용자 확인).
- OpenAI Project Residency는 Global이며 지역 제한 없이 운영하는 방향을 사용자 결정으로 확정. 미국을 포함한 해외 처리 가능성을 고지하며 실제 처리 국가 전체가 확인됐다는 의미는 아님.
- 서비스 가입 대상은 만 14세 이상으로 확정(사용자 결정). 처리방침·이용약관에 반영했으며 가입 단계의 연령 확인은 별도 구현 필요.
- R2 위치 표기는 APAC이며 국가 보장 설정이 아님. 특정 국가로 바꾸어 추정하지 않는다.
- STT는 `/audio/transcriptions`, 정리는 `/responses`에 `store=false`, TTS는 `/audio/speech`.
- DB 답변 내용 삭제와 R2·카카오 비동기 삭제를 구분. 삭제 전 이미 발급된 URL은 만료 또는 파일 삭제까지 유효할 수 있음.
- 아직 구현되지 않은 사진의 수집 예고를 개인정보 수집 목록에서 제거.

## 출시 전 담당자가 확인할 항목

- [x] Railway **운영** 서버와 Postgres 모두 싱가포르임을 운영자가 확인.
- [x] Railway 공식 DPA의 업체명 Railway Corporation과 공식 Privacy Policy의 개인정보 연락처 privacy@railway.com을 확인·반영.
  별도 개별 계약을 체결한 경우에는 그 계약 주체와 대조한다.
- [x] Railway 운영 서버·DB의 싱가포르 배포 지역, 실제 앱 항목·목적·시기·암호화 전송,
  서비스 보관·삭제 기준과 거부·중단 요청 방법을 4번에 반영.
  **완료 범위는 서버·DB 리전 확인과 고지 보완이며 전체 국외 이전 적법성 승인 판정은 아니다.**
- [ ] Railway 업체 운영·서비스 이용정보와 재수탁자의 실제 처리 범위·내부 사본 조건 확인.
  DPA는 주요 처리 업무가 미국에서 이루어지고 현지 저장 옵션과 구분된다고 명시한다.
  싱가포르 리전 선택만으로 모든 처리·로그·내부 사본이 싱가포르에 한정된다고 단정하지 않는다.
- [ ] Cloudflare에 해당 R2 버킷의 개인정보 보관·처리 국가와 재위탁 범위 확인.
  APAC만으로 한국·싱가포르라고 단정하거나 전 세계 국가 목록을 실제 전송 국가로 복사하지 않음.
  아래 R2 근거 검토의 계정 설정 미확인 항목도 완료할 것. 현재 AI 답변은 운영 계정 확인을 대신하지 않음.
- [x] OpenAI Global 유지 결정, 미국을 포함한 해외 처리 가능성·항목·목적·시기·방법·거부 및 기능 제한을 본문에 반영.
- [x] 한국 운영자의 일반 API Services Agreement 기준 수신 법인 OpenAI OpCo, LLC와 공식 개인정보 문의 포털·dpo@openai.com 확인·반영.
- [ ] 별도 개별 계약 유무와 해당 프로젝트의 실제 처리·재위탁 국가 범위는 지원 케이스 #21281068 회신 후 대조.
  확인되지 않은 국가 전체 목록은 기재하지 않으며, Global 운영 선택 자체를 미확정으로 취급하지 않는다.
  Data retention 화면의 API call logging과 ZDR 승인을 혼동하지 않음.
- [x] OpenAI Data controls의 Sharing 세 항목 모두 Disabled임을 사용자 제공 화면으로 확인.
  모델 개선·학습용 자발적 공유 미사용을 본문에 반영. ZDR/MAM 적용을 의미하지는 않음.
- [x] 공개 문서와 사용자가 전달한 AI 지원 답변을 대조해 기본 STT·요약·TTS 보관 조건을 구분.
  AI 지원의 공개 문서 요약은 계정별 처리 국가·계약 법인에 대한 사람 담당자의 확인이 아님.
- [ ] 업체별 국가·수신자와 연락처·항목·목적·시기·방법·보유기간을 앱 국외 이전 안내에 완성.
  계약 이행에 필요한 위탁·보관에 해당하는지 제28조의8의 적용 근거 검토.
  단순 방침 동의가 별도 국외 이전 동의를 자동 대체한다고 판단하지 않음.
- [x] 운영팀이 별도 운영 DB 백업을 생성·보관하지 않음을 확인하고 본문에 반영.
- [ ] 업체 내부 재해복구 사본의 보관·파기 조건 확인. 별도 백업 없음과 구분.
  추후 백업 도입 시 기간·파기 방식·복원 시 삭제 재반영 절차와 본문을 함께 갱신.
- [ ] 파일 삭제 완료 목표와 지연 대응 담당·확인 주기 결정 후 실제로 실행.
  현 구현에는 완료 기한 보장이 없으므로 근거 없이 최대 7일·24시간 완전 삭제를 약속하지 않음.
- [x] 가입 대상을 만 14세 이상으로 결정하고 처리방침·이용약관에 반영.
- [ ] 개인정보 수집 전에 만 14세 이상 여부를 확인하는 가입 흐름 구현 및 테스트.
  현재 가입 화면에는 연령 확인이 없으므로 문구만으로 가입이 차단된다고 보고하지 않음.
  스토어 대상 연령 설정도 일치시킬 것. 가족 페어링·카카오 로그인만으로 연령 확인을 대체하지 않음.
- [ ] 시행일(현재 2026-12-01)과 스토어 개발자 표시·앱 이름·운영자 정보 일치 확인.
- [ ] 로그인 없이 열리는 공개 HTTPS 개인정보 처리방침 URL 마련.
  Google Play에는 앱 내부 본문만으로 충분하지 않으며 접근 가능한 웹 URL도 등록.
- [ ] Google Play용 웹 계정 삭제 요청 페이지 마련: 앱 이름·운영자 이메일·본인 확인 절차·삭제 범위 설명.
  이메일 주소만 콘솔 URL 칸에 입력하지 않음. 확인 절차에서 카카오 비밀번호·토큰 요구 금지.
- [ ] 원스토어 수집·이용 고지·동의 화면, Play 데이터 보안 설문과 실제 앱 권한·SDK·처리방침 일치 확인.

## 공식 근거

- [Google Play 사용자 데이터](https://support.google.com/googleplay/android-developer/answer/10144311?hl=ko): 개인정보 처리방침 공개 URL, 앱 내 접근, 처리 주체·보안·보관·삭제 및 앱 안팎의 계정 삭제 경로.
- [원스토어 상품 검증 가이드라인](https://onestore-dev.gitbook.io/dev/docs/review/one-store-review-guideline): 개인정보 고지·동의, 처리방침 공개와 권리 보장.
- [개인정보 보호법](https://www.law.go.kr/lsInfoP.do?ancYnChk=0&lsId=011357): 제28조의8(국외 이전), 제30조(처리방침), 아동 개인정보 관련 요건.
- [Railway DPA](https://railway.com/legal/dpa), [지역](https://docs.railway.com/deployments/regions), [백업](https://docs.railway.com/volumes/backups).
- [R2 저장 위치](https://developers.cloudflare.com/r2/reference/data-location/): Location Hint는 보장 아님. [Cloudflare DPA](https://www.cloudflare.com/cloudflare-customer-dpa/).
- [OpenAI API 데이터 관리](https://developers.openai.com/api/docs/guides/your-data): STT의 로그·처리 상태 보관 None, 정리·TTS의 기본 악용 방지 로그 보관 및 예외. store=false와 ZDR는 다름.
- [OpenAI 지역 제한](https://developers.openai.com/api/docs/guides/data-residency), [재수탁자 목록](https://openai.com/policies/sub-processor-list/): 목록 전체가 해당 프로젝트의 실제 처리 국가라는 의미는 아님.

공식 정책 확인과 코드 검증은 스토어 승인 또는 법적 적합성의 확정 판정을 대신하지 않는다.

## R2 근거 검토 — 2026-11-29

앱 본문에는 확인 가능한 수탁 목적·항목·전송 시점/암호화·APAC 표시의 한계·서비스 이용 중 보관과
본인 삭제 요청·비동기 재시도·삭제 후 복구 불가 및 업체 내부 사본과의 구분만 반영했다.
계정 ID·키·객체·녹음은 조회하거나 수집하지 않았다.

### 확인 근거

- 사용자 제공 Settings → General 화면: Location은 APAC. Jurisdiction 항목은 보이지 않음.
  **화면의 항목 부재만으로 API 값 default를 확정하지 않는다.**
- R2 공식 [Data location](https://developers.cloudflare.com/r2/reference/data-location/)과
  [Snowflake 연동 문서](https://developers.cloudflare.com/r2/reference/partners/snowflake-regions/):
  관리 화면의 지역 표시는 국가 보장의 근거가 아니며 위치 힌트와 관할 제한은 구분해야 함.
- 공식 [Data security](https://developers.cloudflare.com/r2/reference/data-security/):
  객체·메타데이터 저장 시 암호화와 전송 TLS. 앱 서버는 S3 HTTPS endpoint로 음성을 전송함.
- 공식 [How R2 works](https://developers.cloudflare.com/r2/how-r2-works/):
  요청 게이트웨이·메타데이터·저장 인프라가 구분됨. 실제 국가 목록을 제공하지 않음.
- 공식 [Delete objects](https://developers.cloudflare.com/r2/objects/delete-objects/):
  객체 삭제는 되돌릴 수 없음. 업체 내부 모든 사본의 즉시 삭제 기한을 뜻하지는 않음.
- 공식 [Data Access Logs](https://developers.cloudflare.com/r2/buckets/data-access-logs/):
  해당 기능의 보관 기간은 7일. **이 계정에서 활성화됐다는 확인은 없으므로 앱에 적용 사실로 적지 않음.**

### 출시 전에 실제로 확인할 사항

- [ ] 운영 서버의 `R2_BUCKET_NAME`과 화면에서 확인한 버킷이 같은지 대조.
  현재 화면은 개발용 이름의 버킷이며, 운영용 버킷 설정까지 확인됐다고 추정하지 않음.
- [ ] Data Access Logs의 Enabled/Disabled 확인. 사용하면 수집 항목·목적·7일 보관과
  실제 처리 범위를 방침에 반영. 다른 제품의 Audit Logs·Logpull 기간을 대입하지 않음.
- [ ] 실제 lifecycle·lock·local uploads 설정을 운영자가 확인.
  과거 답변은 API 403 실패였는데 후속 AI 답변에 default·lifecycle·lock·local uploads의
  ‘계정 직접 조회’가 등장함. 성공한 API 원문이나 화면 근거가 없어 아직 설정 확정으로 처리하지 않음.
  미완료 업로드 중단 7일과 완성된 음성 파일의 보관·만료 기간을 구분할 것.
- [ ] Cloudflare 계약 수신 법인·개인정보 연락처와 실제 저장·처리·재위탁 국가 범위 확인.
  `Cloudflare, Inc.`나 ‘국외에만 저장’·‘전 세계 로그 저장’을 해당 계정 사실로 단정하지 않음.
- [ ] 업체 내부 사본·운영 기록의 보관·파기 조건 및 실제 대응 가능한 삭제 완료 목표 확정.
  공개 문서나 AI 요약에 없다는 이유로 사본 없음·즉시 완전 삭제를 약속하지 않음.

AI 답변의 ‘R2 관할 제한은 모두 별도 유료 기능’이라는 문구는 일반 R2 관할과
Data Localization Suite를 혼동할 가능성이 있어 반영하지 않았다. DPA·SCC의 존재만으로
한국의 국외 이전 고지 요건이 충족된다고 판단하지 않는다.
위 항목이 남아 있으므로 PR #104는 Draft를 유지한다. 남은 정보를 본문에 빈칸·조건부 문구로 공개하지 않는다.

## OpenAI 사람 담당자 확인 경로

[OpenAI 도움말](https://help.openai.com/) 오른쪽 아래 지원 말풍선의 기존 대화에서
사람 담당자 검토를 요청한다. 즉시 연결이나 응답 시점이 보장되는 경로는 아니다.
“공개 문서 요약 대신 한국 국외 이전 고지를 위해 해당 조직·프로젝트의 처리 국가 범위,
적용 수신 법인과 개인정보 연락처를 사람 담당자가 확인해 주세요”라고 요청한다.
필요하면 조직·프로젝트 ID를 비공개 지원 대화에 제공하되 API 키나 사용자 음성은 보내지 않는다.
[공식 지원 안내](https://help.openai.com/en/articles/6614161-how-can-i-contact-support).


## Railway 고지 보완 — 2026-11-29

사용자가 운영 서버와 DB 모두 싱가포르임을 재확인하여 리전 확인은 완료로 관리한다.
앱 4번에 수신 업체·연락처, 서비스 서버·DB 이전 국가, 실제 항목·목적·시기·방법,
5·6번 보관·삭제 기준과 거부 방법·서비스 제한을 명시했다.

공식 [DPA](https://railway.com/legal/dpa) 서두의 계약 법인명은 Railway Corporation이며,
Transfers of Personal Data에는 주요 처리 업무의 미국 처리와 현지 저장 옵션이 구분돼 있다.
공식 [Privacy Policy](https://railway.com/legal/privacy)의 개인정보 문의처는 privacy@railway.com이다.
이 정책의 개발자 계정 정보·서비스 이용정보 처리와 앱 이용자 DB의 싱가포르 저장을 혼동하지 않는다.
블로그 예시의 이메일·전화번호를 앱 수집 항목으로 추가하지 않았으며, 계약 종료 즉시 모든 사본 삭제나
Railway의 모든 처리 국가 확인 완료를 약속하지 않았다. R2·OpenAI 미확정 항목은 그대로 유지한다.


## OpenAI Global 유지 및 고지 보완 — 2026-11-29

사용자는 미국 전용 프로젝트로 이전하는 대신 기존 Global 설정을 유지하기로 결정했다.
이번 수정은 앱 처리방침 문구와 운영 기록만 변경하며 키·호스트·모델·계정 설정을 변경하지 않는다.
배포 시 실제 OPENAI_BASE_URL과 프로젝트 설정이 이 고지와 일치하는지는 운영자가 확인한다.

- 미국을 포함한 해외 인프라에서 처리·보관될 수 있음을 고지하고 미국 전용·국내 전용 보장을 하지 않는다.
- 코드에 맞춰 부모 녹음(STT), 질문·변환 글(정리), 자녀 답변 글(TTS), 생성 결과를 구분한다.
- 별도 계정 식별 필드는 전송하지 않더라도 음성·글 속 개인정보가 함께 전송될 수 있음을 명시한다. 자동 익명화 기능을 구현했다고 주장하지 않는다.
- API의 기본 학습 미사용 및 운영팀 자발적 공유 미사용, store=false의 범위, STT와 정리/TTS 보관 조건의 차이는 유지한다.
- 처리정지·삭제 요청 이메일과 AI 기능 제한을 안내한다. 이 문구 변경이 가입 화면의 고지·동의를 새로 구현하는 것은 아니다.
- 비용·신규 모델 우선 지원 같은 홍보성 주장은 처리방침에 넣지 않는다.

공식 [API Services Agreement](https://openai.com/policies/services-agreement/)는 EEA·스위스 외 고객의
일반 계약 주체를 OpenAI OpCo, LLC로 정한다. 개별 주문서·별도 계약이 있다면 해당 계약을 우선 대조한다.
공식 [Privacy Policy](https://openai.com/policies/privacy-policy/)는 문의 포털과 dpo@openai.com을 안내한다.
API 입력·출력의 보관 조건은 소비자 ChatGPT 안내가 아닌 [API 데이터 문서](https://developers.openai.com/api/docs/guides/your-data)를 사용한다.
국외 이전 고지 항목과 적용 근거는 별도 검토 항목으로 유지하며, ‘심사 피드백이 오기 전에는 법적 의무가 없다’고 해석하지 않는다.
