-- vote-deadline.js 준비: 부하테스트 방마다 "오늘 회차, 투표 중" 상태를 만든다. 마감은 내일 15:00이다.
-- 서버 시계를 내일 14:59 근처로 옮겨서 측정한다 (측정용 이미지, LOADTEST_CLOCK_OFFSET_SECONDS).
-- 먼저 sql/cleanup/vote-deadline.sql로 오늘 회차를 지운 뒤에 돌린다. 운영 서버에서 돌리지 않는다.
--
-- 코드가 투표 때 보는 것만 맞춘다 (VoteSubmitService.submit):
-- - 회차 상태 VOTING, 마감 = 회차 날짜 다음 날 15:00
-- - 명단(round_participants)에 있고 can_vote, 들어온 시각이 vote_started_at보다 늦지 않음
-- vote_started_at은 내일 03:00으로 둔다 (멤버가 들어온 오늘보다 뒤, 옮긴 시계보다 앞).

DROP TEMPORARY TABLE IF EXISTS lt_rooms;
CREATE TEMPORARY TABLE lt_rooms (room_id BIGINT PRIMARY KEY)
SELECT DISTINCT rm.room_id
FROM room_members rm
JOIN users u ON u.id = rm.user_id
WHERE u.toss_anon_key LIKE 'test-lt%' AND rm.left_at IS NULL;

START TRANSACTION;

INSERT INTO rounds (created_at, updated_at, round_date, status, version, vote_started_at, room_id)
SELECT NOW(6), NOW(6), CURDATE(), 'VOTING', 0, TIMESTAMP(CURDATE() + INTERVAL 1 DAY, '03:00:00'), l.room_id
FROM lt_rooms l;

INSERT INTO round_participants (created_at, updated_at, bad_count, can_vote, is_candidate, member_id, round_id)
SELECT NOW(6), NOW(6), 0, b'1', b'1', rm.id, r.id
FROM rounds r
JOIN lt_rooms l ON l.room_id = r.room_id
JOIN room_members rm ON rm.room_id = r.room_id AND rm.left_at IS NULL
WHERE r.round_date = CURDATE();

COMMIT;

SELECT CURDATE() AS round_date,
       COUNT(DISTINCT r.id) AS voting_rounds,
       COUNT(p.id) AS participants,
       TIMESTAMP(CURDATE() + INTERVAL 1 DAY, '15:00:00') AS closes_at
FROM rounds r
JOIN lt_rooms l ON l.room_id = r.room_id
LEFT JOIN round_participants p ON p.round_id = r.id
WHERE r.round_date = CURDATE() AND r.status = 'VOTING';
