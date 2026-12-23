-- 적재한 Mock 데이터 검증
-- 규칙별 위반 건수를 출력하고, 하나라도 위반하면 오류를 내 COMMIT 전에 중단한다.
-- 01-member.sql과 같은 세션에서 실행한다. (@mock_now와 임시 테이블 mock_place, mock_post 사용)

DROP TEMPORARY TABLE IF EXISTS mock_verification, mock_verification_gate;

CREATE TEMPORARY TABLE mock_verification (
    rule_name       VARCHAR(100) NOT NULL,
    violation_count INT          NOT NULL
);

-- ===================== 1. 회원 =====================

INSERT INTO mock_verification
SELECT '회원: 활동 회원 250명과 시연 계정 3명', ABS(COUNT(*) - 253)
FROM member
WHERE email LIKE '%@mock.momentseoul.test';

INSERT INTO mock_verification
SELECT '회원: 비밀번호는 BCrypt 해시', COUNT(*)
FROM member
WHERE email LIKE '%@mock.momentseoul.test'
  AND NOT REGEXP_LIKE(password, '^[$]2[aby][$][0-9]{2}[$][./A-Za-z0-9]{53}$', 'c');

INSERT INTO mock_verification
SELECT '회원: 닉네임은 공백 없이 2~10자', COUNT(*)
FROM member
WHERE email LIKE '%@mock.momentseoul.test'
  AND (CHAR_LENGTH(nickname) NOT BETWEEN 2 AND 10 OR nickname REGEXP '[[:space:]]');

-- ===================== 2. 게시글 =====================

INSERT INTO mock_verification
SELECT '게시글: 강남구·성동구 각 150건, 그 외 23개 자치구 각 30건',
       COUNT(IF(counted.post_count <> IF(counted.zone_name IN ('강남구', '성동구'), 150, 30), 1, NULL))
           + ABS(COUNT(*) - 25)
FROM (
         SELECT z.zone_name, COUNT(p.post_id) AS post_count
         FROM post p
                  JOIN member m ON m.member_id = p.member_id
                  JOIN zone z ON z.zone_id = p.zone_id
         WHERE m.email LIKE 'mock%@mock.momentseoul.test'
         GROUP BY z.zone_name
     ) counted;

INSERT INTO mock_verification
SELECT '게시글: 본문은 공백이 아닌 1~1000자', COUNT(*)
FROM post p
         JOIN member m ON m.member_id = p.member_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND CHAR_LENGTH(TRIM(p.content)) NOT BETWEEN 1 AND 1000;

INSERT INTO mock_verification
SELECT '게시글: 작성 좌표가 게시글 Zone 내부', COUNT(*)
FROM post p
         JOIN member m ON m.member_id = p.member_id
         JOIN zone z ON z.zone_id = p.zone_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND NOT ST_Contains(
        z.boundary,
        ST_GeomFromText(CONCAT('POINT(', p.longitude, ' ', p.latitude, ')'), 4326, 'axis-order=long-lat')
          );

INSERT INTO mock_verification
SELECT '게시글: resident_type이 등록 동네 기준과 일치', COUNT(*)
FROM post p
         JOIN member m ON m.member_id = p.member_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND p.resident_type <> IF(m.zone_id <=> p.zone_id, 'RESIDENT', 'VISITOR');

INSERT INTO mock_verification
SELECT '게시글: 같은 회원·Zone은 24시간 이상 간격', COUNT(*)
FROM (
         SELECT p.created_at,
                LAG(p.created_at) OVER (PARTITION BY p.member_id, p.zone_id ORDER BY p.created_at) AS previous_created_at
         FROM post p
                  JOIN member m ON m.member_id = p.member_id
         WHERE m.email LIKE '%@mock.momentseoul.test'
           AND p.status = 'ACTIVE'
     ) history
WHERE history.created_at < history.previous_created_at + INTERVAL 24 HOUR;

INSERT INTO mock_verification
SELECT '게시글: 작성 일시가 시연 기준 최근 7일 이내', COUNT(*)
FROM post p
         JOIN member m ON m.member_id = p.member_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND p.created_at NOT BETWEEN @mock_now - INTERVAL 7 DAY AND @mock_now;

INSERT INTO mock_verification
SELECT '게시글: 7일 모두 Zone별 게시글이 존재', ABS(COUNT(*) - 175)
FROM (
         SELECT p.zone_id, TIMESTAMPDIFF(DAY, p.created_at, @mock_now) AS days_ago
         FROM post p
                  JOIN member m ON m.member_id = p.member_id
         WHERE m.email LIKE '%@mock.momentseoul.test'
         GROUP BY p.zone_id, days_ago
     ) daily;

INSERT INTO mock_verification
SELECT '게시글: post_id 순서와 작성 일시 순서가 일치', COUNT(*)
FROM (
         SELECT p.created_at,
                LAG(p.created_at) OVER (ORDER BY p.post_id) AS previous_created_at
         FROM post p
                  JOIN member m ON m.member_id = p.member_id
         WHERE m.email LIKE '%@mock.momentseoul.test'
     ) history
WHERE history.created_at < history.previous_created_at;

INSERT INTO mock_verification
SELECT '게시글: 시연 계정은 게시글 없음', COUNT(*)
FROM post p
         JOIN member m ON m.member_id = p.member_id
WHERE m.email LIKE 'demo-%@mock.momentseoul.test';

-- ===================== 3. 장소·페르소나 =====================

INSERT INTO mock_verification
SELECT '장소: 좌표가 해당 자치구 내부', COUNT(*)
FROM mock_place mp
         LEFT JOIN zone z ON z.zone_name = mp.zone_name
WHERE z.zone_id IS NULL
   OR NOT ST_Contains(
        z.boundary,
        ST_GeomFromText(CONCAT('POINT(', mp.longitude, ' ', mp.latitude, ')'), 4326, 'axis-order=long-lat')
          );

INSERT INTO mock_verification
SELECT '장소: 모든 장소를 서로 다른 회원 3명 이상이 언급', COUNT(*)
FROM (
         SELECT mp.place_name
         FROM mock_place mp
                  LEFT JOIN mock_post p ON p.place_name = mp.place_name
         GROUP BY mp.place_name
         HAVING COUNT(DISTINCT p.member_id) < 3
     ) rarely_mentioned;

INSERT INTO mock_verification
SELECT '장소: 선릉역 반경 500m에서 작성된 카페 글의 카페가 3곳 이상', IF(COUNT(DISTINCT place_name) >= 3, 0, 1)
FROM mock_post
WHERE zone_name = '강남구'
  AND category = 'CAFE'
  AND ST_Distance_Sphere(POINT(longitude, latitude), POINT(127.048203, 37.504286)) <= 500;

INSERT INTO mock_verification
SELECT '장소: 성수역 반경 500m에서 작성된 카페 글의 카페가 3곳 이상', IF(COUNT(DISTINCT place_name) >= 3, 0, 1)
FROM mock_post
WHERE zone_name = '성동구'
  AND category = 'CAFE'
  AND ST_Distance_Sphere(POINT(longitude, latitude), POINT(127.055961, 37.544581)) <= 500;

INSERT INTO mock_verification
SELECT '페르소나: 모든 자치구에 5개 페르소나의 글이 존재', ABS(COUNT(DISTINCT zone_name, persona) - 125)
FROM mock_post;

INSERT INTO mock_verification
SELECT '본문: 치환되지 않은 문구가 없음', COUNT(*)
FROM mock_post
WHERE content REGEXP '[{}]';

INSERT INTO mock_verification
SELECT '본문: 같은 자치구에 같은 본문이 없음', COUNT(*) - COUNT(DISTINCT zone_id, content)
FROM mock_post;

-- ===================== 4. 댓글 =====================

INSERT INTO mock_verification
SELECT '댓글: 원 댓글과 대댓글이 모두 존재', 2 - COUNT(DISTINCT c.parent_comment_id IS NULL)
FROM comment c
         JOIN member m ON m.member_id = c.member_id
WHERE m.email LIKE '%@mock.momentseoul.test';

INSERT INTO mock_verification
SELECT '댓글: 본문은 공백이 아닌 1~500자', COUNT(*)
FROM comment c
         JOIN member m ON m.member_id = c.member_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND CHAR_LENGTH(TRIM(c.content)) NOT BETWEEN 1 AND 500;

INSERT INTO mock_verification
SELECT '댓글: resident_type이 등록 동네 기준과 일치', COUNT(*)
FROM comment c
         JOIN member m ON m.member_id = c.member_id
         JOIN post p ON p.post_id = c.post_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND c.resident_type <> IF(m.zone_id <=> p.zone_id, 'RESIDENT', 'VISITOR');

INSERT INTO mock_verification
SELECT '댓글: 모든 자치구에 주민과 방문객의 원 댓글이 존재', ABS(COUNT(DISTINCT p.zone_id, c.resident_type) - 50)
FROM comment c
         JOIN member m ON m.member_id = c.member_id
         JOIN post p ON p.post_id = c.post_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND c.parent_comment_id IS NULL;

INSERT INTO mock_verification
SELECT '댓글: 대댓글은 같은 게시글의 원 댓글만 참조 (depth 1)', COUNT(*)
FROM comment reply
         JOIN comment parent ON parent.comment_id = reply.parent_comment_id
         JOIN member m ON m.member_id = reply.member_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND (parent.parent_comment_id IS NOT NULL OR parent.post_id <> reply.post_id);

INSERT INTO mock_verification
SELECT '댓글: 게시글·원 댓글 이후, 시연 기준 이전에 작성', COUNT(*)
FROM comment c
         JOIN member m ON m.member_id = c.member_id
         JOIN post p ON p.post_id = c.post_id
         LEFT JOIN comment parent ON parent.comment_id = c.parent_comment_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND (c.created_at < p.created_at
    OR c.created_at < COALESCE(parent.created_at, p.created_at)
    OR c.created_at > @mock_now);

-- ===================== 5. 좋아요 =====================

INSERT INTO mock_verification
SELECT '좋아요: 1건 이상 존재', IF(COUNT(*) > 0, 0, 1)
FROM post_like pl
         JOIN member m ON m.member_id = pl.member_id
WHERE m.email LIKE '%@mock.momentseoul.test';

INSERT INTO mock_verification
SELECT '좋아요: 게시글 이후, 시연 기준 이전에 생성', COUNT(*)
FROM post_like pl
         JOIN member m ON m.member_id = pl.member_id
         JOIN post p ON p.post_id = pl.post_id
WHERE m.email LIKE '%@mock.momentseoul.test'
  AND (pl.created_at < p.created_at OR pl.created_at > @mock_now);

-- ===================== 6. 결과 =====================

SELECT rule_name, violation_count, IF(violation_count = 0, 'OK', 'FAIL') AS result
FROM mock_verification;

SELECT z.zone_name,
       COUNT(*) AS posts,
       SUM(p.resident_type = 'RESIDENT') AS resident_posts,
       SUM((SELECT COUNT(*) FROM comment c WHERE c.post_id = p.post_id)) AS comments,
       SUM((SELECT COUNT(*) FROM post_like pl WHERE pl.post_id = p.post_id)) AS likes,
       MIN(p.created_at) AS oldest_post,
       MAX(p.created_at) AS latest_post
FROM post p
         JOIN member m ON m.member_id = p.member_id
         JOIN zone z ON z.zone_id = p.zone_id
WHERE m.email LIKE '%@mock.momentseoul.test'
GROUP BY z.zone_name
ORDER BY z.zone_name;

CREATE TEMPORARY TABLE mock_verification_gate (
    violation_count INT NOT NULL,
    CONSTRAINT ck_mock_data_rule_violated CHECK (violation_count = 0)
);

INSERT INTO mock_verification_gate
SELECT violation_count
FROM mock_verification;
