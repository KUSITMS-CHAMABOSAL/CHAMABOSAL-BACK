-- seed/history.sql 결과 확인. 결과 문서의 "데이터 규모"에 옮긴다.
SELECT 'lt 사용자' AS item, COUNT(*) AS cnt FROM users WHERE toss_anon_key LIKE 'test-lt%'
UNION ALL
SELECT 'lt 방', COUNT(DISTINCT rm.room_id)
FROM room_members rm JOIN users u ON u.id = rm.user_id WHERE u.toss_anon_key LIKE 'test-lt%' AND rm.left_at IS NULL
UNION ALL
SELECT '전체 회차', COUNT(*) FROM rounds
UNION ALL
SELECT '전체 인증', COUNT(*) FROM certifications
UNION ALL
SELECT '전체 나발', COUNT(*) FROM nabal_losses
UNION ALL
SELECT '전체 장부', COUNT(*) FROM rice_histories;

-- 그룹별 사용자당 평균 (장부 행, 인증 수)
SELECT CASE
         WHEN no <= 40 THEN '1~40 (인증 365일)'
         WHEN no <= 80 THEN '41~80 (장부 1,000)'
         WHEN no <= 120 THEN '81~120 (장부 10,000)'
         ELSE '나머지' END AS grp,
       COUNT(*) AS users,
       ROUND(AVG(rice_rows)) AS avg_rice_rows,
       ROUND(AVG(cert_rows)) AS avg_cert_rows,
       ROUND(AVG(nabal_rows)) AS avg_nabal_rows
FROM (
  SELECT CAST(SUBSTRING(u.toss_anon_key, 8) AS UNSIGNED) AS no,
         (SELECT COUNT(*) FROM rice_histories r WHERE r.user_id = u.id) AS rice_rows,
         (SELECT COUNT(*) FROM certifications c JOIN room_members rm ON rm.id = c.member_id WHERE rm.user_id = u.id) AS cert_rows,
         (SELECT COUNT(*) FROM nabal_losses n WHERE n.user_id = u.id) AS nabal_rows
  FROM users u WHERE u.toss_anon_key LIKE 'test-lt%'
) t
GROUP BY grp ORDER BY MIN(no);
