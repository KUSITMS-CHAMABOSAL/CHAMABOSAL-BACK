-- vote-deadline.js 뒤 정합성 확인. 오늘 회차(마감 내일 15:00)의 부하테스트 방만 본다.
-- '0행이어야 함' 섹션은 모두 비어 있어야 한다. 시각(created_at·vote_closed_at)은 옮긴 서버 시계 기준이다.

SET @round_date = CURDATE();
SET @closes_at = TIMESTAMP(CURDATE() + INTERVAL 1 DAY, '15:00:00');

DROP TEMPORARY TABLE IF EXISTS lt_rounds;
CREATE TEMPORARY TABLE lt_rounds (id BIGINT PRIMARY KEY)
SELECT DISTINCT r.id
FROM rounds r
JOIN room_members rm ON rm.room_id = r.room_id
JOIN users u ON u.id = rm.user_id
WHERE u.toss_anon_key LIKE 'test-lt%' AND r.round_date = @round_date;

SELECT '같은 회차에 두 번 투표한 멤버 (0행이어야 함)' AS section;
SELECT v.round_id, v.voter_member_id, COUNT(*) AS cnt
FROM votes v JOIN lt_rounds r ON r.id = v.round_id
GROUP BY v.round_id, v.voter_member_id
HAVING COUNT(*) > 1;

-- 마감은 받은 시각으로 판단해서(VOTE-03 11번) 15:00 전에 받은 투표는 15:00 뒤에 저장될 수 있다.
-- 대신 마감 배치가 그 방을 닫은 뒤에 저장된 투표는 방 행 락 때문에 없어야 한다.
-- 전원 투표로 닫힌 방은 마지막 표가 마감 시각보다 조금 늦게 찍히므로(15:00 뒤에도 생김) 마감 배치로 닫힌 방만 본다.
-- 배치로 닫힌 방 = 투표권 있는 명단 중 투표하지 않은 사람이 남은 방.
-- "15:00 뒤에 보냈는데 저장된 투표"는 k6의 vote_after_ok == 0으로 본다.
SELECT '마감 배치가 닫은 뒤에 저장된 투표 (0행이어야 함)' AS section;
SELECT v.id, v.round_id, v.created_at, rr.vote_closed_at
FROM votes v
JOIN lt_rounds r ON r.id = v.round_id
JOIN rounds rr ON rr.id = v.round_id
WHERE rr.status <> 'VOTING' AND v.created_at > rr.vote_closed_at
  AND (SELECT COUNT(*) FROM votes x WHERE x.round_id = rr.id)
    < (SELECT COUNT(*) FROM round_participants p WHERE p.round_id = rr.id AND p.can_vote);

SELECT '공양미 적립이 정확히 5석 1건이 아닌 투표 (0행이어야 함)' AS section;
SELECT v.id, COUNT(h.id) AS rows_, COALESCE(SUM(h.delta), 0) AS total
FROM votes v
JOIN lt_rounds r ON r.id = v.round_id
LEFT JOIN rice_histories h ON h.ref_type = 'VOTE' AND h.ref_id = v.id AND h.reason = 'VOTE'
GROUP BY v.id
HAVING COUNT(h.id) <> 1 OR COALESCE(SUM(h.delta), 0) <> 5;

SELECT '전원 투표했는데 아직 투표 중인 회차 (0행이어야 함)' AS section;
SELECT r.id
FROM rounds r JOIN lt_rounds l ON l.id = r.id
WHERE r.status = 'VOTING'
  AND (SELECT COUNT(*) FROM round_participants p WHERE p.round_id = r.id AND p.can_vote)
    = (SELECT COUNT(*) FROM votes v WHERE v.round_id = r.id);

SELECT '요약 (k6 vote_before_ok와 비교)' AS section;
-- MySQL은 한 쿼리에서 임시 테이블을 두 번 열 수 없어 lt_rounds는 한 번만 쓴다
SELECT COUNT(*) INTO @votes FROM votes v JOIN lt_rounds r ON r.id = v.round_id;
SELECT @round_date AS round_date,
       @votes AS votes,
       COALESCE(SUM(r.status = 'VOTING'), 0) AS still_voting,
       COALESCE(SUM(r.status <> 'VOTING' AND r.vote_closed_at < @closes_at), 0) AS closed_before_15,
       COALESCE(SUM(r.status <> 'VOTING' AND r.vote_closed_at >= @closes_at), 0) AS closed_from_15,
       MAX(r.vote_closed_at) AS last_closed_at
FROM rounds r JOIN lt_rounds l ON l.id = r.id;
