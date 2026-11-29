-- 부하테스트 방에 쌓인 기록을 넣는다. scripts/prepare.js로 사용자·방을 만든 뒤 실행한다.
-- 다시 실행해도 된다 (INSERT IGNORE). 대상은 `test-lt%` 사용자와 그 방뿐이다.
--
-- 그룹 (사용자 번호 기준)
-- - 1~40   (방 1~10)  : 지난 회차·인증 365일 → 캘린더 증가 측정
-- - 41~80             : 공양미 장부 1,000행  → 곳간 증가 측정
-- - 81~120            : 공양미 장부 10,000행 → 곳간 증가 측정
-- - 나머지             : 지난 회차·인증 30일, 장부 100행 (출시 한 달 뒤 가정)
-- - 모든 멤버          : 빠진 나발 (번호 % 39)개 → 오늘 탭 측정

SET SESSION cte_max_recursion_depth = 20000;

DROP TEMPORARY TABLE IF EXISTS lt_seq;
CREATE TEMPORARY TABLE lt_seq (n INT PRIMARY KEY);
INSERT INTO lt_seq
WITH RECURSIVE s (n) AS (SELECT 1 UNION ALL SELECT n + 1 FROM s WHERE n < 10000)
SELECT n FROM s;

DROP TEMPORARY TABLE IF EXISTS lt_members;
CREATE TEMPORARY TABLE lt_members AS
SELECT rm.id AS member_id, rm.room_id, u.id AS user_id,
       CAST(SUBSTRING(u.toss_anon_key, 8) AS UNSIGNED) AS no
FROM users u
JOIN room_members rm ON rm.user_id = u.id AND rm.left_at IS NULL
WHERE u.toss_anon_key LIKE 'test-lt%';

DROP TEMPORARY TABLE IF EXISTS lt_rooms;
CREATE TEMPORARY TABLE lt_rooms AS
SELECT room_id, CASE WHEN MIN(no) <= 40 THEN 365 ELSE 30 END AS days
FROM lt_members
GROUP BY room_id;

-- 지난 회차: 어제부터 거꾸로. 결과는 모두 발표된 상태
INSERT IGNORE INTO rounds (created_at, updated_at, round_date, status, result_type, version,
                           vote_started_at, vote_closed_at, room_id)
SELECT NOW(6), NOW(6), CURDATE() - INTERVAL s.n DAY, 'ANNOUNCED', 'ALL_SAFE', 0,
       TIMESTAMP(CURDATE() - INTERVAL s.n - 1 DAY, '03:00:00'),
       TIMESTAMP(CURDATE() - INTERVAL s.n - 1 DAY, '15:00:00'),
       r.room_id
FROM lt_rooms r
JOIN lt_seq s ON s.n <= r.days;

-- 인증: 회차마다 멤버 80%가 인증, 그중 일부는 못 참음
INSERT IGNORE INTO certifications (created_at, updated_at, certified_at, result, spent_amount, memo,
                                   member_id, round_id)
SELECT NOW(6), NOW(6), TIMESTAMP(ro.round_date, '21:00:00'),
       IF((m.member_id + ro.id) % 4 = 0, 'FAILED', 'ENDURED'),
       IF((m.member_id + ro.id) % 4 = 0, 12000, NULL),
       'lt',
       m.member_id, ro.id
FROM lt_members m
JOIN rounds ro ON ro.room_id = m.room_id AND ro.round_date < CURDATE()
WHERE (m.member_id + DAYOFYEAR(ro.round_date)) % 5 <> 0;

-- 빠진 나발: 본 것으로 처리해 팝업이 뜨지 않게 함
INSERT IGNORE INTO nabal_losses (created_at, updated_at, nabal_number, round_date, seen_at, room_id, user_id)
SELECT NOW(6), NOW(6), s.n, CURDATE() - INTERVAL s.n DAY, NOW(6), m.room_id, m.user_id
FROM lt_members m
JOIN lt_seq s ON s.n <= m.no % 39;

-- 공양미 장부. ref_id는 실제 기록과 겹치지 않게 10억부터
INSERT IGNORE INTO rice_histories (created_at, updated_at, delta, reason, ref_type, ref_id, room_id, user_id)
SELECT NOW(6), NOW(6), 1, 'REACTION', 'CERTIFICATION', 1000000000 + s.n, m.room_id, m.user_id
FROM lt_members m
JOIN lt_seq s ON s.n <= CASE
    WHEN m.no BETWEEN 41 AND 80 THEN 1000
    WHEN m.no BETWEEN 81 AND 120 THEN 10000
    ELSE 100 END;

-- 지난 결과는 본 것으로 처리
UPDATE room_members rm
JOIN lt_members m ON m.member_id = rm.id
SET rm.seen_result_round_date = CURDATE() - INTERVAL 1 DAY;
