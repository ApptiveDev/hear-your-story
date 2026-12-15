# 역할별·순차 질문 전환 안내

브랜치: `feature/role-based-question-sequence`. API 담당자 확인: [Issue #111](https://github.com/ApptiveDev/hear-your-story/issues/111).

## 확정 정책

- 사용자 가입일이 아닌 페어링 완료일을 한국 시간 1일차로 사용한다.
- 다음 한국 날짜에 2번, 미접속·미답변일도 진행한다. 새 페어는 다시 1번.
- 기존 페어는 원래 paired_at 기준이며 활성화일로 일괄 리셋하지 않는다.
- 이미 배정된 질문·기록을 바꾸지 않는다. 오늘 이미 배정된 질문도 그대로 유지한다.
- 100개 중 65개는 공통 문구, 35개는 부모·자녀 문구가 다르다.
- ‘부모 단독’ 표기도 부모 녹음 + 자녀 글 답변 구조는 유지한다. 자녀에게는 원문에 있는 꼬리 질문/반응 안내를 보여준다.
- 부모·자녀가 같은 ID의 질문을 받으며 text만 조회자 역할별로 다르다.
- 101번 이후는 추가 콘텐츠 필요. 자동 반복하지 않고 미등록 회차는 기존 404 오류를 사용한다.
- 카테고리 매핑: 현재·취향=DAILY_LIFE, 비교·서로=FAMILY, 회상=MEMORY. 원문의 운영 메모는 질문에 노출하지 않는다.

## 1단계: 코드 배포 (스테이징 먼저)

팀 리뷰 후 병합·배포한다. 기본 `QUESTION_SEQUENCE_ENABLED=false`이므로 날짜별 기존 동작을 유지한다.
Flyway V6(child_text), V7(day_number, scheduled_date nullable)가 적용됐는지 확인한다.
스키마는 추가 변경만 하며 사용자·기존 질문·답변을 삭제하지 않는다.

```sql
SELECT version, description, success
FROM flyway_schema_history
WHERE version IN ('6', '7') ORDER BY installed_rank;
```

## 2단계: 100개 등록

Railway에서 대상이 스테이징인지 운영인지 먼저 확인한다. SQL의 current_database()만으로
환경을 구별할 수는 없다. 같은 DB 이름을 여러 환경에서 사용할 수 있기 때문이다.
저장소 최신 브랜치를 받은 Mac 터미널에서 다음을 실행한다.

```bash
railway connect Postgres --environment staging
```

psql 프롬프트에서 다음을 입력한다. 경로에 공백이 있으면 작은따옴표로 감싼다.

```sql
\conninfo
SELECT current_database();
\i '/Users/jesuji/Documents/4team/backend/scripts/seed-launch-questions.sql'
```

다른 팀원의 컴퓨터에서는 저장소 경로를 해당 컴퓨터에 맞춰 바꾼다.
스크립트는 100개 입력을 검증하고 COMMIT까지 수행한다. 기존 회차의 문구·카테고리·상태가 다르거나
ID 충돌이면 ON_ERROR_STOP으로 중단하며 커밋하지 않는다. 오류 후 같은 세션을 유지할 경우
`ROLLBACK;`으로 해제하고 충돌을 확인한다. 무작정 DELETE/TRUNCATE로 해결하지 않는다.
같은 내용으로 재실행하면 중복이 생기지 않는다. 기존 날짜별 질문은 건드리지 않는다.

확인 결과는 registered_questions=100, first_day=1, last_day=100, role_specific_questions=35여야 한다.

```sql
SELECT day_number, text AS parent_or_common_text, COALESCE(child_text, text) AS child_text, active
FROM questions WHERE day_number BETWEEN 1 AND 100 ORDER BY day_number;
```

## 3단계: 활성화·QA

Railway 백엔드 Variables에 `QUESTION_SEQUENCE_ENABLED=true`를 넣고 배포가 Active인지 확인한다.
DB를 등록하기 전에 켜면 새 질문 배정이 404로 실패할 수 있다.

- 신규 페어: 1번 짜장면·짬뽕 질문. 두 사람의 assignment.id가 같아야 한다.
- 부모·자녀별 문구: 페어링 5일차에 부모 ‘어릴 때 친구들과…’, 자녀 ‘요즘 친구들과…’.
- 문구가 다르면 자녀 question.audioUrl은 null이어야 한다.
- 양쪽 답변 후 책장·달력의 질문도 조회자 문구여야 한다.
- 재실행/같은 날 재요청은 같은 Assignment를 유지한다.
- 새 페어는 1번부터 시작하고 기존 과거 기록은 보존한다.
- 기존 가입·로그인·탈퇴·상대 답변 공개 동작도 확인한다.

5일을 기다리지 않는 자동 테스트는 QuestionSelectorTest와 QuestionSequenceControllerTest에 있다.
실기기 QA를 위해 운영 사용자의 paired_at을 임의로 수정하지 않는다.

## 4단계: 운영 적용

스테이징 확인 후 동일 코드를 운영에 배포한다. `--environment production` 접속에서
동일 SQL 등록·확인을 수행하고 운영 백엔드 설정만 true로 전환한다. 실제 환경 이름이 다르면
Railway에 표시된 이름을 사용한다. 운영 사용자·답변 초기화는 불필요하다.

설정 false 복귀는 새 Assignment의 날짜별 배정만 복구한다. 이미 생성한 Assignment는 유지한다.
스키마를 되돌리거나 순차 질문을 삭제하지 않는다. 기존 날짜 질문이 준비되지 않았으면 false 복귀만으로
문제가 해결되지는 않는다. 특히 이전 코드 버전으로 되돌리기 전에는 nullable scheduled_date 호환성을 확인한다.

## 프론트 전달

응답 필드·타입이 같아 모델 변경은 없다. 서버가 고른 question.text를 오늘·책장·달력에서 그대로 표시한다.
서로 다른 문구여도 ID가 같으므로 앱에서 질문을 임의로 합치거나 별개로 생성하지 않는다.
자녀 안내 음성 null은 기존 숨김 처리를 사용한다. 같은 데이터 구조의 자녀용 Mock과 파싱 테스트를 추가했다.
제목이 부모용으로 하드코딩돼 있거나 캐시가 계정 간 공유되는지 실기기에서 확인한다.

## 남은 운영 결정

100일 이후 사용할 질문 추가, 기존 페어도 전체 1번부터 시작해야 하는지 여부는 별도 정책이다.
현재는 과거 페어링 날짜를 존중하며 100일 이후 자동 반복은 구현하지 않았다.


## 작성 당시 검증 결과

아래 테스트 개수와 환경 제약은 이 전환 작업 당시의 기록이다. 현재 전체 CI 결과나 운영 활성화 상태를 뜻하지 않는다.

- 백엔드 전체 `./gradlew check --no-daemon`: 150개 테스트 통과, 형식·린트 통과.
- 프론트 format·analyze 및 전체 테스트 406개 통과.
- 한국 날짜 경계, 미접속일 진행, 100·101일차, 기존 날짜 모드, 기존 Assignment 보존,
  재페어링, 오늘·책장·달력 역할별 문구와 안내 음성 제한을 자동 테스트로 확인했다.
- 실제 Railway DB에는 접속·등록하지 않았다. PostgreSQL에서 등록 SQL 실행·재실행과
  실기기 QA는 스테이징에서 별도 확인해야 한다. 로컬 Docker가 실행 중이지 않아 실제 PostgreSQL 실행 검증은 하지 못했다.
