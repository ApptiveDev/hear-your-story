\set ON_ERROR_STOP on
-- V6/V7 migration 배포 후 실행. 질문·사용자·답변을 덮어쓰거나 삭제하지 않는다.
BEGIN;
SET LOCAL lock_timeout = '5s';
SET LOCAL statement_timeout = '30s';
CREATE TEMP TABLE launch_question_input (
    day_number integer PRIMARY KEY,
    text varchar(500) NOT NULL,
    child_text varchar(500),
    category varchar(50) NOT NULL
) ON COMMIT DROP;
INSERT INTO launch_question_input (day_number, text, child_text, category) VALUES
    (1, '짜장면과 짬뽕 중 하나를 고른다면 무엇인가요? 이유도 들려주세요.', NULL, 'FAMILY'),
    (2, '요즘 즐겨 먹는 음식이 있나요?', NULL, 'DAILY_LIFE'),
    (3, '오늘 점심은 무엇을 먹었나요?', NULL, 'FAMILY'),
    (4, '쉬는 날엔 주로 무엇을 하며 보내나요?', NULL, 'DAILY_LIFE'),
    (5, '어릴 때 친구들과 자주 하던 놀이가 있나요?', '요즘 친구들과 자주 하는 놀이가 있나요?', 'MEMORY'),
    (6, '산과 바다 중 놀러 간다면 어디가 좋은가요?', NULL, 'FAMILY'),
    (7, '자녀가 좋아하는 음식은 무엇일까요?', '엄마·아빠가 좋아하는 음식은 무엇일까요?', 'FAMILY'),
    (8, '하루 중 좋아하는 시간대는 언제인가요?', NULL, 'DAILY_LIFE'),
    (9, '학교에서 먹었던 도시락이나 급식 중 기억나는 메뉴가 있나요?', '급식에 나오면 반가운 메뉴가 있나요?', 'MEMORY'),
    (10, '오늘 본 것 중 기억에 남는 풍경이 있나요?', NULL, 'DAILY_LIFE'),
    (11, '좋아하는 계절과 그 이유를 들려주세요.', NULL, 'DAILY_LIFE'),
    (12, '어릴 때 꿈은 무엇이었나요?', '커서 해보고 싶은 일이 있나요?', 'MEMORY'),
    (13, '어릴 때 살던 동네에서 자주 가던 가게가 있었나요?', '우리 동네에서 자주 가는 가게가 있나요?', 'MEMORY'),
    (14, '요즘 상대에게 고마웠던 일이 있나요?', NULL, 'FAMILY'),
    (15, '요즘 자주 보는 프로그램이나 영상이 있나요?', NULL, 'DAILY_LIFE'),
    (16, '학교 다닐 때 재미있었던 수업이나 과목이 있나요?', '요즘 학교에서 재미있는 수업이나 과목이 있나요?', 'MEMORY'),
    (17, '아침형과 저녁형 중 나는 어느 쪽인가요?', NULL, 'FAMILY'),
    (18, '젊을 때 즐겨 듣던 노래나 좋아하던 가수가 있나요?', '엄마·아빠가 젊을 때 즐겨 듣던 노래는 무엇이었을까요?', 'MEMORY'),
    (19, '할머니, 할아버지 댁에 가면 주로 무엇을 하며 지냈나요?', '할머니, 할아버지 댁에 가면 주로 무엇을 하나요?', 'MEMORY'),
    (20, '요즘 나를 웃게 하는 것은 무엇인가요?', NULL, 'DAILY_LIFE'),
    (21, '둘이 같이 가보고 싶은 곳이 있나요?', NULL, 'FAMILY'),
    (22, '우리 집 명절 하면 떠오르는 풍경이 있나요?', NULL, 'MEMORY'),
    (23, '요즘 새로 해보고 싶은 일이 있나요?', NULL, 'DAILY_LIFE'),
    (24, '스무 살 무렵 하고 싶었던 일이나 꿈꾸던 게 있었나요?', '엄마·아빠는 스무 살 때 무엇을 하고 싶었을까요?', 'MEMORY'),
    (25, '수학여행이나 소풍에서 있었던 일 중 기억나는 것이 있나요?', '소풍이나 체험학습에서 있었던 일 중 기억나는 것이 있나요?', 'MEMORY'),
    (26, '상대를 닮고 싶은 점이 있다면 무엇인가요?', NULL, 'FAMILY'),
    (27, '친구들끼리 혹은 혼자 떠났던 여행 중 떠오르는 곳이 있나요?', '부모님 이야기를 듣고 궁금한 점을 하나 물어봐 주세요.', 'MEMORY'),
    (28, '요즘 자주 쓰는 물건 하나를 소개해 주세요.', NULL, 'DAILY_LIFE'),
    (29, '스스로 뿌듯했던 순간 하나를 들려주세요.', NULL, 'MEMORY'),
    (30, '이번 주말에 같이 해보고 싶은 것이 있나요?', NULL, 'FAMILY'),
    (31, '아침에 일어나면 보통 무엇부터 하나요?', NULL, 'DAILY_LIFE'),
    (32, '어릴 때 집에서 키우던 동물이나 식물이 있었나요?', '지금 키워 보고 싶은 동물이나 식물이 있나요?', 'MEMORY'),
    (33, '비 오는 날과 맑은 날 중 어느 쪽이 더 좋은가요?', NULL, 'FAMILY'),
    (34, '어릴 때 집안일을 도왔던 기억이 있나요?', '요즘 집에서 맡아서 하는 일이 있나요?', 'MEMORY'),
    (35, '요즘 자주 연락하는 친구는 어떤 사람인가요?', NULL, 'DAILY_LIFE'),
    (36, '자녀가 요즘 자주 듣는 노래는 무엇일까요?', '엄마·아빠가 요즘 자주 듣는 노래는 무엇일까요?', 'FAMILY'),
    (37, '어릴 때 불리던 별명이 있나요?', NULL, 'MEMORY'),
    (38, '요즘 즐겨 입는 옷이나 아끼는 옷이 있나요?', NULL, 'DAILY_LIFE'),
    (39, '젊을 때 유행하던 옷이나 머리 모양이 기억나나요?', '엄마·아빠가 젊을 때는 어떤 옷이나 머리 모양이 유행했을까요?', 'MEMORY'),
    (40, '상대에게 해주고 싶은 요리가 있나요?', NULL, 'FAMILY'),
    (41, '요즘 잠들기 전에 주로 무엇을 하나요?', NULL, 'DAILY_LIFE'),
    (42, '어릴 때 즐겨 보던 만화나 TV 프로그램이 있나요?', '엄마·아빠는 어릴 때 어떤 만화나 TV 프로그램을 봤을까요?', 'MEMORY'),
    (43, '짠 음식과 단 음식 중 어느 쪽에 더 손이 가나요?', NULL, 'FAMILY'),
    (44, '어릴 때 겨울이면 무엇을 하며 놀았나요?', '겨울이 되면 해보고 싶은 놀이가 있나요?', 'MEMORY'),
    (45, '요즘 집에서 좋아하는 자리는 어디인가요?', NULL, 'DAILY_LIFE'),
    (46, '자녀가 자주 하는 말버릇은 무엇일까요?', '엄마·아빠가 자주 하는 말버릇은 무엇일까요?', 'FAMILY'),
    (47, '학교 가는 길에 기억나는 풍경이 있나요?', NULL, 'MEMORY'),
    (48, '요즘 배우고 있거나 연습 중인 것이 있나요?', NULL, 'DAILY_LIFE'),
    (49, '젊을 때 했던 일 중 기억나는 일이 있나요?', '부모님 이야기를 듣고 궁금한 점을 하나 물어봐 주세요.', 'MEMORY'),
    (50, '우리 가족만 아는 웃긴 일이 있나요?', NULL, 'FAMILY'),
    (51, '요즘 자주 가는 장소가 있나요?', NULL, 'DAILY_LIFE'),
    (52, '어릴 때 용돈을 받으면 주로 무엇을 샀나요?', '용돈을 받으면 주로 어디에 쓰나요?', 'MEMORY'),
    (53, '강아지와 고양이 중 어느 쪽이 더 좋은가요?', NULL, 'FAMILY'),
    (54, '우리 가족이 함께 자주 먹던 음식이 있나요?', NULL, 'MEMORY'),
    (55, '요즘 마음이 편해지는 순간은 언제인가요?', NULL, 'DAILY_LIFE'),
    (56, '자녀가 요즘 갖고 싶은 물건은 무엇일까요?', '엄마·아빠가 요즘 갖고 싶은 물건은 무엇일까요?', 'FAMILY'),
    (57, '젊을 때 친구들과 자주 가던 곳이 있었나요?', '엄마·아빠는 젊을 때 친구들과 어디서 놀았을까요?', 'MEMORY'),
    (58, '요즘 감사하다고 느끼는 일이 있나요?', NULL, 'DAILY_LIFE'),
    (59, '어릴 때 무서워하던 것이 있었나요?', '요즘 무섭거나 겁나는 것이 있나요?', 'MEMORY'),
    (60, '상대에게 배우고 싶은 것이 있나요?', NULL, 'FAMILY'),
    (61, '요즘 즐겨 하는 운동이나 산책 코스가 있나요?', NULL, 'DAILY_LIFE'),
    (62, '우리 집에 있던 오래된 물건 중 기억나는 게 있나요?', NULL, 'MEMORY'),
    (63, '아침밥은 밥과 빵 중 어느 쪽이 좋은가요?', NULL, 'FAMILY'),
    (64, '학교 다닐 때 칭찬받았던 일이 있나요?', '요즘 학교에서 칭찬받은 일이 있나요?', 'MEMORY'),
    (65, '요즘 나만의 작은 습관이 있나요?', NULL, 'DAILY_LIFE'),
    (66, '우리 둘이 닮았다고 느낄 때는 언제인가요?', NULL, 'FAMILY'),
    (67, '자녀가 태어났을 때 어떤 마음이었나요?', '엄마·아빠 이야기를 듣고 하고 싶은 말을 남겨 주세요.', 'MEMORY'),
    (68, '요즘 기다려지는 날이 있나요?', NULL, 'DAILY_LIFE'),
    (69, '젊을 때 즐겨 먹던 간식이나 군것질이 있나요?', '엄마·아빠는 젊을 때 어떤 간식을 즐겨 먹었을까요?', 'MEMORY'),
    (70, '함께 사진을 찍는다면 어디서 찍고 싶나요?', NULL, 'FAMILY'),
    (71, '요즘 휴대폰으로 자주 하는 것은 무엇인가요?', NULL, 'DAILY_LIFE'),
    (72, '어릴 때 생일은 어떻게 보냈나요?', '지난 생일에 기억나는 일이 있나요?', 'MEMORY'),
    (73, '여행 갈 때 계획파와 즉흥파 중 나는 어느 쪽인가요?', NULL, 'FAMILY'),
    (74, '어릴 때 살던 집은 어떤 모습이었나요?', '우리 집을 처음 오는 사람에게 소개한다면 어떻게 말할까요?', 'MEMORY'),
    (75, '요즘 나에게 주고 싶은 작은 선물이 있나요?', NULL, 'DAILY_LIFE'),
    (76, '자녀가 쉬는 날 하고 싶은 일은 무엇일까요?', '엄마·아빠가 쉬는 날 하고 싶은 일은 무엇일까요?', 'FAMILY'),
    (77, '학창 시절 방학에는 무엇을 하며 보냈나요?', '이번 방학에 하고 싶은 일이 있나요?', 'MEMORY'),
    (78, '요즘 새로 좋아하게 된 것이 있나요?', NULL, 'DAILY_LIFE'),
    (79, '사회생활을 하며 만난 사람 중 고마운 사람이 있나요?', '부모님 이야기를 듣고 궁금한 점을 하나 물어봐 주세요.', 'MEMORY'),
    (80, '상대에게 지금 바로 하고 싶은 말이 있나요?', NULL, 'FAMILY'),
    (81, '요즘 즐겨 마시는 음료가 있나요?', NULL, 'DAILY_LIFE'),
    (82, '우리 가족이 함께 자주 하던 일이 있나요?', NULL, 'MEMORY'),
    (83, '놀이공원과 동물원 중 어디에 가고 싶나요?', NULL, 'FAMILY'),
    (84, '어릴 때 혼나면서도 자주 하던 장난이 있나요?', '엄마·아빠는 어릴 때 어떤 장난을 쳤을까요?', 'MEMORY'),
    (85, '요즘 응원하고 있는 사람이나 팀이 있나요?', NULL, 'DAILY_LIFE'),
    (86, '10년 뒤 우리 가족은 어떤 모습일까요?', NULL, 'FAMILY'),
    (87, '스스로 용기를 냈던 순간이 있나요?', NULL, 'MEMORY'),
    (88, '요즘 자주 떠올리는 사람이 있나요?', NULL, 'DAILY_LIFE'),
    (89, '힘들 때 힘이 되어 준 말이 있었나요?', '요즘 들은 말 중 힘이 된 말이 있나요?', 'MEMORY'),
    (90, '상대를 한 단어로 표현한다면 무엇인가요?', NULL, 'FAMILY'),
    (91, '요즘 하루를 마무리하며 드는 생각은 무엇인가요?', NULL, 'DAILY_LIFE'),
    (92, '지금까지 잘했다고 생각하는 선택이 있나요?', NULL, 'MEMORY'),
    (93, '함께 배워 보고 싶은 것이 있나요?', NULL, 'FAMILY'),
    (94, '자녀가 어렸을 때 기억나는 장면이 있나요?', '이야기를 듣고 떠오른 기억이 있다면 덧붙여 주세요.', 'MEMORY'),
    (95, '요즘 나에게 해주고 싶은 칭찬이 있나요?', NULL, 'DAILY_LIFE'),
    (96, '우리 가족만의 약속을 하나 만든다면 무엇이 좋을까요?', NULL, 'FAMILY'),
    (97, '다시 그 나이로 돌아간다면 해보고 싶은 일이 있나요?', '엄마·아빠 나이가 되면 해보고 싶은 일이 있나요?', 'MEMORY'),
    (98, '답하면서 새로 알게 된 내 모습이 있나요?', NULL, 'DAILY_LIFE'),
    (99, '그동안 나눈 이야기 중 기억에 남는 이야기가 있나요?', NULL, 'MEMORY'),
    (100, '100일 동안 상대에게 고마웠던 마음을 들려주세요.', NULL, 'FAMILY');

INSERT INTO questions (id, scheduled_date, day_number, text, child_text, category, audio_url, active)
SELECT 'qst_launch_' || lpad(day_number::text, 3, '0'), NULL, day_number, text, child_text, category, NULL, TRUE
FROM launch_question_input
ON CONFLICT (day_number) DO NOTHING;

-- 이미 같은 회차에 다른 문구가 있으면 전체 작업을 취소한다. 기존 이야기 질문 변경 방지.
DO $$
BEGIN
    IF (SELECT COUNT(*) FROM questions q JOIN launch_question_input i USING (day_number)
        WHERE q.text = i.text AND q.child_text IS NOT DISTINCT FROM i.child_text
          AND q.category = i.category AND q.active AND q.audio_url IS NULL
          AND q.scheduled_date IS NULL) <> 100 THEN
        RAISE EXCEPTION 'Question catalog differs from input. No changes committed; review existing rows.';
    END IF;
END $$;

SELECT COUNT(*) AS registered_questions, MIN(day_number) AS first_day, MAX(day_number) AS last_day,
       COUNT(child_text) AS role_specific_questions
FROM questions WHERE day_number BETWEEN 1 AND 100;
COMMIT;
