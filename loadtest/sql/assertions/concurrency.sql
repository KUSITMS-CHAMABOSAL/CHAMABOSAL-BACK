-- 동시성 시나리오 뒤 정합성 확인. 모든 결과가 0행이어야 한다.

SELECT '정원 초과 방 (0행이어야 함)' AS section;
SELECT room_id, COUNT(*) AS members
FROM room_members
WHERE left_at IS NULL
GROUP BY room_id
HAVING COUNT(*) > 4;

SELECT '같은 방에 두 번 들어간 사용자 (0행이어야 함)' AS section;
SELECT room_id, user_id, COUNT(*) AS cnt
FROM room_members
WHERE left_at IS NULL AND user_id IS NOT NULL
GROUP BY room_id, user_id
HAVING COUNT(*) > 1;

SELECT '잔액이 음수인 부하테스트 사용자 (0행이어야 함)' AS section;
SELECT r.user_id, SUM(r.delta) AS balance
FROM rice_histories r
JOIN users u ON u.id = r.user_id
WHERE u.toss_anon_key LIKE 'test-lt%'
GROUP BY r.user_id
HAVING SUM(r.delta) < 0;

SELECT '같은 아이템을 두 번 가진 사용자 (0행이어야 함)' AS section;
SELECT user_id, item_id, COUNT(*) AS cnt
FROM user_items
GROUP BY user_id, item_id
HAVING COUNT(*) > 1;
