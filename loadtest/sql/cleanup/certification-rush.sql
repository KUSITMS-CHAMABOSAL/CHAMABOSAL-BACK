-- certification-rush.js를 다시 돌리기 전에, 부하테스트 방의 지금 회차(03:00 전이면 전날)와 거기서 생긴 기록을 지운다.
-- 사용자당 회차에 인증이 하나라서 지우지 않으면 두 번째 실행은 전부 CERT_001이 된다.
-- 부하테스트 방(test-lt 사용자가 있는 방)만 건드린다. 운영 서버에서 돌리지 않는다.
--
-- 한 솥은 부하테스트 방 것을 통째로 지운다 (측정 전 0개였음, 2026-12-02 확인).
-- 1회 실행에 방마다 40석이라 목표 300석을 채우지 않으므로 방의 솥 완성 칸은 건드리지 않는다.

SET @round_date = IF(CURTIME() < '03:00:00', CURDATE() - INTERVAL 1 DAY, CURDATE());

DROP TEMPORARY TABLE IF EXISTS lt_rooms;
CREATE TEMPORARY TABLE lt_rooms (room_id BIGINT PRIMARY KEY)
SELECT DISTINCT rm.room_id
FROM room_members rm
JOIN users u ON u.id = rm.user_id
WHERE u.toss_anon_key LIKE 'test-lt%';

DROP TEMPORARY TABLE IF EXISTS lt_rounds;
CREATE TEMPORARY TABLE lt_rounds (id BIGINT PRIMARY KEY)
SELECT r.id FROM rounds r JOIN lt_rooms l ON l.room_id = r.room_id WHERE r.round_date = @round_date;

DROP TEMPORARY TABLE IF EXISTS lt_certs;
CREATE TEMPORARY TABLE lt_certs (id BIGINT PRIMARY KEY)
SELECT c.id FROM certifications c JOIN lt_rounds r ON r.id = c.round_id;

DROP TEMPORARY TABLE IF EXISTS lt_pots;
CREATE TEMPORARY TABLE lt_pots (id BIGINT PRIMARY KEY)
SELECT rp.id FROM room_pots rp JOIN lt_rooms l ON l.room_id = rp.room_id;

START TRANSACTION;

DELETE h FROM rice_histories h JOIN lt_certs c ON h.ref_type = 'CERTIFICATION' AND h.ref_id = c.id;
DELETE h FROM rice_histories h JOIN lt_pots p ON h.ref_type = 'ROOM_POT' AND h.ref_id = p.id;
DELETE pc FROM pot_contributions pc JOIN lt_pots p ON p.id = pc.pot_id;
DELETE rp FROM room_pots rp JOIN lt_pots p ON p.id = rp.id;

DELETE x FROM reactions x JOIN lt_certs c ON c.id = x.certification_id;
DELETE x FROM votes x JOIN lt_rounds r ON r.id = x.round_id;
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
       (SELECT COUNT(*) FROM lt_certs) AS deleted_certifications,
       (SELECT COUNT(*) FROM lt_pots) AS deleted_pots;
