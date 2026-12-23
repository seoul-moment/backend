-- Mock 좋아요 생성
-- 02-post.sql과 같은 세션에서 실행한다. (임시 테이블 mock_post 사용)

-- 게시글마다 인기도를 다르게 두어 좋아요가 0개인 글부터 수십 개인 글까지 섞이게 한다.
-- 시연 계정의 글에는 15개 이상 배정한다.
-- 최근 글은 2분당 1개로 제한하고, 작성자 본인의 좋아요는 만들지 않는다.
INSERT INTO post_like (post_id, member_id, created_at)
WITH liked_post AS (
    SELECT post_id,
           member_id AS author_id,
           created_at AS post_created_at,
           content AS seed,
           TIMESTAMPDIFF(SECOND, created_at, @mock_now) AS post_age,
           GREATEST(
               POW(CONV(LEFT(SHA2(CONCAT('like-count-', content), 256), 8), 16, 10) / 4294967296, 2),
               IF(is_demo, 0.3, 0)
           ) AS popularity
    FROM mock_post
),
liker AS (
    SELECT lp.*,
           m.member_id AS liker_id,
           CONV(LEFT(SHA2(CONCAT('like-time-', lp.seed, m.email), 256), 8), 16, 10) / 4294967296 AS time_rand,
           ROW_NUMBER() OVER (
               PARTITION BY lp.post_id
               ORDER BY SHA2(CONCAT('liker-', lp.seed, m.email), 256)
           ) AS like_no
    FROM liked_post lp
    JOIN member m ON m.member_id <> lp.author_id
    WHERE m.email LIKE 'mock%@mock.momentseoul.test'
)
SELECT post_id,
       liker_id,
       post_created_at + INTERVAL FLOOR(POW(time_rand, 2) * LEAST(post_age, 172800)) SECOND AS liked_at
FROM liker
WHERE like_no <= LEAST(FLOOR(popularity * 50), post_age DIV 120)
ORDER BY liked_at, post_id, liker_id;
