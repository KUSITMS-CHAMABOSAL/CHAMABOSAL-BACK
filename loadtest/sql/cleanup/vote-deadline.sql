-- vote-deadline.js 준비 전·측정 뒤 정리: 부하테스트 방의 오늘 회차와 거기서 생긴 기록을 지운다.
-- certification-rush 정리에 투표·결과 공양미(ref_type VOTE·ROUND)를 더했다. 부하테스트 방만 건드린다. 운영 서버에서 돌리지 않는다.
-- 한 솥은 부하테스트 방 것을 통째로 지운다 (투표 1회 실행에 방마다 20석이라 목표 300석을 채우지 않음).

SET @round_date = CURDATE();

DROP TEMPORARY TABLE IF EXISTS lt_rooms;
CREATE TEMPORARY TABLE lt_rooms (room_id BIGINT PRIMARY KEY)
SELECT DISTINCT rm.room_id
FROM room_members rm
JOIN users u ON u.id = rm.user_id
WHERE u.toss_anon_key LIKE 'test-lt%';

DROP TEMPORARY TABLE IF EXISTS lt_rounds;
CREATE TEMPORARY TABLE lt_rounds (id BIGINT PRIMARY KEY)
SELECT r.id FROM rounds r JOIN lt_rooms l ON l.room_id = r.room_id WHERE r.round_date = @round_date;

DROP TEMPORARY TABLE IF EXISTS lt_votes;
CREATE TEMPORARY TABLE lt_votes (id BIGINT PRIMARY KEY)
SELECT v.id FROM votes v JOIN lt_rounds r ON r.id = v.round_id;

DROP TEMPORARY TABLE IF EXISTS lt_certs;
CREATE TEMPORARY TABLE lt_certs (id BIGINT PRIMARY KEY)
SELECT c.id FROM certifications c JOIN lt_rounds r ON r.id = c.round_id;

DROP TEMPORARY TABLE IF EXISTS lt_pots;
CREATE TEMPORARY TABLE lt_pots (id BIGINT PRIMARY KEY)
SELECT rp.id FROM room_pots rp JOIN lt_rooms l ON l.room_id = rp.room_id;

START TRANSACTION;

DELETE h FROM rice_histories h JOIN lt_votes v ON h.ref_type = 'VOTE' AND h.ref_id = v.id;
DELETE h FROM rice_histories h JOIN lt_rounds r ON h.ref_type = 'ROUND' AND h.ref_id = r.id;
DELETE h FROM rice_histories h JOIN lt_certs c ON h.ref_type = 'CERTIFICATION' AND h.ref_id = c.id;
DELETE h FROM rice_histories h JOIN lt_pots p ON h.ref_type = 'ROOM_POT' AND h.ref_id = p.id;
DELETE pc FROM pot_contributions pc JOIN lt_pots p ON p.id = pc.pot_id;
DELETE rp FROM room_pots rp JOIN lt_pots p ON p.id = rp.id;

DELETE x FROM reactions x JOIN lt_certs c ON c.id = x.certification_id;
DELETE x FROM votes x JOIN lt_votes v ON v.id = x.id;
DELETE x FROM taps x JOIN lt_rounds r ON r.id = x.round_id;
DELETE x FROM tap_starts x JOIN lt_rounds r ON r.id = x.round_id;
DELETE x FROM pokes x JOIN lt_rounds r ON r.id = x.round_id;
DELETE x FROM round_participants x JOIN lt_rounds r ON r.id = x.round_id;
DELETE x FROM certifications x JOIN lt_certs c ON c.id = x.id;
-- 방어권을 쓴 회차가 있으면 여기서 외래 키 오류로 멈춘다. 이 시나리오는 방어권을 쓰지 않는다.
DELETE x FROM rounds x JOIN lt_rounds r ON r.id = x.id;

COMMIT;

SELECT @round_date AS round_date,
       (SELECT COUNT(*) FROM lt_rounds) AS deleted_rounds,
       (SELECT COUNT(*) FROM lt_votes) AS deleted_votes,
       (SELECT COUNT(*) FROM lt_pots) AS deleted_pots;
