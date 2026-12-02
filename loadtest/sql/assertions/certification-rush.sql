-- certification-rush.js 뒤 정합성 확인. 지금 회차(03:00 전이면 전날) 부하테스트 방만 본다.
-- '0행이어야 함' 섹션은 모두 비어 있어야 한다. 마지막 요약은 k6의 cert_success·vote_started와 맞춰 본다.

SET @round_date = IF(CURTIME() < '03:00:00', CURDATE() - INTERVAL 1 DAY, CURDATE());

DROP TEMPORARY TABLE IF EXISTS lt_rooms;
CREATE TEMPORARY TABLE lt_rooms (room_id BIGINT PRIMARY KEY)
SELECT DISTINCT rm.room_id
FROM room_members rm
JOIN users u ON u.id = rm.user_id
WHERE u.toss_anon_key LIKE 'test-lt%';

DROP TEMPORARY TABLE IF EXISTS lt_certs;
CREATE TEMPORARY TABLE lt_certs (id BIGINT PRIMARY KEY, round_id BIGINT, member_id BIGINT)
SELECT c.id, c.round_id, c.member_id
FROM certifications c
JOIN rounds r ON r.id = c.round_id
JOIN lt_rooms l ON l.room_id = r.room_id
WHERE r.round_date = @round_date AND c.deleted_at IS NULL;

SELECT '같은 회차에 두 번 인증한 멤버 (0행이어야 함)' AS section;
SELECT round_id, member_id, COUNT(*) AS cnt
FROM lt_certs
GROUP BY round_id, member_id
HAVING COUNT(*) > 1;

SELECT '공양미 적립이 정확히 10석 1건이 아닌 인증 (0행이어야 함)' AS section;
SELECT c.id, COUNT(h.id) AS rows_, COALESCE(SUM(h.delta), 0) AS total
FROM lt_certs c
LEFT JOIN rice_histories h ON h.ref_type = 'CERTIFICATION' AND h.ref_id = c.id AND h.reason = 'CERTIFICATION'
GROUP BY c.id
HAVING COUNT(h.id) <> 1 OR COALESCE(SUM(h.delta), 0) <> 10;

SELECT '한 솥 적립이 정확히 10석 1건이 아닌 인증 (0행이어야 함)' AS section;
SELECT c.id, COUNT(p.id) AS rows_, COALESCE(SUM(p.delta), 0) AS total
FROM lt_certs c
LEFT JOIN pot_contributions p ON p.reason = 'CERTIFICATION' AND p.ref_id = c.id AND p.member_id = c.member_id
GROUP BY c.id
HAVING COUNT(p.id) <> 1 OR COALESCE(SUM(p.delta), 0) <> 10;

SELECT '솥 금액과 적립 기록 합이 다른 솥 (0행이어야 함)' AS section;
SELECT rp.id, rp.amount, COALESCE(SUM(p.delta), 0) + rp.carried_over AS contributed
FROM room_pots rp
JOIN lt_rooms l ON l.room_id = rp.room_id
LEFT JOIN pot_contributions p ON p.pot_id = rp.id
GROUP BY rp.id, rp.amount, rp.carried_over
HAVING rp.amount <> COALESCE(SUM(p.delta), 0) + rp.carried_over;

SELECT '멤버 전원(3명 이상)이 인증했는데 아직 인증 중인 회차 (0행이어야 함)' AS section;
SELECT r.id, r.room_id
FROM rounds r
JOIN lt_rooms l ON l.room_id = r.room_id
WHERE r.round_date = @round_date AND r.status = 'CERTIFYING'
  AND (SELECT COUNT(*) FROM room_members m WHERE m.room_id = r.room_id AND m.left_at IS NULL) >= 3
  AND NOT EXISTS (
    SELECT 1 FROM room_members m
    WHERE m.room_id = r.room_id AND m.left_at IS NULL
      AND NOT EXISTS (SELECT 1 FROM lt_certs c WHERE c.round_id = r.id AND c.member_id = m.id));

SELECT '투표 명단 수가 현재 멤버 수와 다른 투표 회차 (0행이어야 함)' AS section;
SELECT r.id, r.room_id,
       (SELECT COUNT(*) FROM round_participants p WHERE p.round_id = r.id) AS participants,
       (SELECT COUNT(*) FROM room_members m WHERE m.room_id = r.room_id AND m.left_at IS NULL) AS members
FROM rounds r
JOIN lt_rooms l ON l.room_id = r.room_id
WHERE r.round_date = @round_date AND r.status <> 'CERTIFYING'
HAVING participants <> members;

SELECT '요약 (k6 cert_success·vote_started와 비교)' AS section;
-- MySQL은 한 쿼리에서 임시 테이블을 두 번 열 수 없어 lt_rooms는 한 번만 쓴다
SELECT @round_date AS round_date,
       (SELECT COUNT(*) FROM lt_certs) AS certifications,
       COALESCE(SUM(r.status = 'VOTING'), 0) AS voting_rounds,
       COALESCE(SUM(r.status = 'CERTIFYING'), 0) AS certifying_rounds
FROM rounds r
JOIN lt_rooms l ON l.room_id = r.room_id
WHERE r.round_date = @round_date;
