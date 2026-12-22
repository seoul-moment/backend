-- Mock 게시글 990건 생성 (강남구·성동구 각 150건, 그 외 23개 자치구 각 30건)
-- 01-member.sql, 02-post-place.sql, 02-post-template.sql과 같은 세션에서 실행한다.

DROP TEMPORARY TABLE IF EXISTS mock_persona_hub, mock_post_plan, mock_post_place, mock_post;

-- ===================== 1. 작성자·작성 일시 배정 =====================

-- 페르소나별 주요 활동 거점. 등록 동네가 아닌 곳에 글을 쓸 때 우선해서 고른다.
CREATE TEMPORARY TABLE mock_persona_hub (
    persona   VARCHAR(10) NOT NULL,
    zone_name VARCHAR(20) NOT NULL,
    PRIMARY KEY (persona, zone_name)
);

INSERT INTO mock_persona_hub (persona, zone_name)
VALUES ('STUDENT', '서대문구'), ('STUDENT', '마포구'), ('STUDENT', '관악구'), ('STUDENT', '성동구'),
       ('FAMILY', '마포구'), ('FAMILY', '용산구'), ('FAMILY', '송파구'), ('FAMILY', '노원구'), ('FAMILY', '강동구'),
       ('WORKER', '강남구'), ('WORKER', '영등포구'), ('WORKER', '종로구'), ('WORKER', '성동구'),
       ('PET', '마포구'), ('PET', '성동구'), ('PET', '송파구'), ('PET', '광진구'), ('PET', '용산구');

-- 회원마다 등록 동네를 포함해 최대 4개 Zone에서 글을 쓴다. 토박이(LOCAL)는 등록 동네에서만 쓴다.
-- 후보는 Zone마다 하루 1건이며 작성 시각은 08시~다음 날 01시다. 같은 Zone은 24시간 이상,
-- 다른 Zone은 4시간 이상 벌려 짧은 시간에 먼 동네를 오간 것처럼 보이지 않게 한다.
CREATE TEMPORARY TABLE mock_post_plan AS
WITH RECURSIVE day_offset AS (
    SELECT 0 AS days_ago
    UNION ALL
    SELECT days_ago + 1 FROM day_offset WHERE days_ago < 6
),
writer AS (
    SELECT m.member_id,
           m.email,
           p.persona,
           z.zone_id,
           z.zone_name,
           IF(m.zone_id <=> z.zone_id, 'RESIDENT', 'VISITOR') AS resident_type,
           CONV(LEFT(SHA2(CONCAT('post-base-', m.email), 256), 8), 16, 10) / 4294967296 AS base_rand,
           CONV(LEFT(SHA2(CONCAT('post-gap-', m.email), 256), 8), 16, 10) / 4294967296 AS gap_rand,
           ROW_NUMBER() OVER (
               PARTITION BY m.member_id
               ORDER BY IF(m.zone_id <=> z.zone_id, 0, 1),
                        CONV(LEFT(SHA2(CONCAT('post-zone-', m.email, z.zone_name), 256), 8), 16, 10)
                        * IF(h.zone_name IS NULL, 1, 0.3)
           ) AS visit_no
    FROM mock_member_persona p
    JOIN member m ON m.member_id = p.member_id
    CROSS JOIN zone z
    LEFT JOIN mock_persona_hub h ON h.persona = p.persona AND h.zone_name = z.zone_name
),
active_writer AS (
    SELECT w.*,
           28800 + FLOOR(((w.base_rand + (w.visit_no - 1) / 4) MOD 1) * 61200) AS second_of_day
    FROM writer w
    WHERE w.visit_no <= IF(w.persona = 'LOCAL', 1, 4)
),
candidate AS (
    SELECT w.*,
           d.days_ago,
           (TIME_TO_SEC(TIME(@mock_now)) - w.second_of_day + 172800) MOD 86400
               + d.days_ago * (86400 + FLOOR(w.gap_rand * 600)) AS seconds_ago
    FROM active_writer w
    CROSS JOIN day_offset d
),
ranked AS (
    SELECT c.*,
           CONV(LEFT(SHA2(CONCAT('post-pick-', c.email, c.zone_name, c.days_ago), 256), 8), 16, 10)
               * IF(c.resident_type = 'RESIDENT', 1, 3) AS pick_order
    FROM candidate c
    WHERE c.seconds_ago BETWEEN 60 AND 604740
),
-- Zone마다 날짜별 1건, 페르소나별 2건을 먼저 확보한 뒤 나머지를 채운다.
prioritized AS (
    SELECT r.*,
           ROW_NUMBER() OVER (PARTITION BY r.zone_id, r.seconds_ago DIV 86400 ORDER BY r.pick_order) AS day_no,
           ROW_NUMBER() OVER (PARTITION BY r.zone_id, r.persona ORDER BY r.pick_order) AS persona_no
    FROM ranked r
),
picked AS (
    SELECT p.*,
           ROW_NUMBER() OVER (
               PARTITION BY p.zone_id
               ORDER BY IF(p.day_no <= 1 OR p.persona_no <= 2, 0, 1), p.pick_order
           ) AS pick_no
    FROM prioritized p
)
SELECT member_id,
       zone_id,
       zone_name,
       resident_type,
       persona,
       @mock_now - INTERVAL seconds_ago SECOND AS created_at,
    ROW_NUMBER() OVER (PARTITION BY zone_id ORDER BY member_id, seconds_ago DESC) AS post_no
FROM picked
WHERE pick_no <= IF(zone_name IN ('강남구', '성동구'), 150, 30);

-- ===================== 2. 장소 배정 =====================

-- 회원 순서로 번호를 매긴 게시글에 Zone의 장소를 돌아가며 배정한다.
-- 한 회원의 글(최대 7건)은 Zone의 장소 수(10곳 이상)보다 적으므로, 같은 장소는 항상 서로 다른 회원이 언급한다.
CREATE TEMPORARY TABLE mock_post_place AS
WITH numbered_place AS (
    SELECT p.*,
           ROW_NUMBER() OVER (PARTITION BY p.zone_name ORDER BY SHA2(CONCAT('place-', p.place_name), 256)) AS place_no,
           COUNT(*) OVER (PARTITION BY p.zone_name) AS place_count
    FROM mock_place p
)
SELECT pp.*,
       np.category,
       np.place_name,
       np.highlight,
       np.latitude,
       np.longitude,
       ROW_NUMBER() OVER (
           PARTITION BY pp.zone_id, pp.persona, np.category
           ORDER BY SHA2(CONCAT('sentence-', np.place_name, pp.post_no), 256)
       ) - 1 + CRC32(CONCAT(pp.zone_name, pp.persona, np.category)) MOD 24 AS sentence_no
FROM mock_post_plan pp
         JOIN numbered_place np ON np.zone_name = pp.zone_name
    AND np.place_no = (pp.post_no - 1) MOD np.place_count + 1;

-- ===================== 3. 본문·작성 위치 배정 =====================

-- 문장 4개와 마무리 6개의 조합 24가지를 순서대로 사용해 같은 Zone에 같은 본문이 나오지 않게 한다.
-- 작성 위치는 장소 좌표에서 최대 약 60m 이동하며, Zone 경계를 벗어나면 장소 좌표를 그대로 쓴다.
CREATE TEMPORARY TABLE mock_post AS
WITH located AS (
    SELECT pp.*,
           TRIM(REPLACE(REPLACE(REPLACE(
               CONCAT(t.content, ' ', e.content),
               '{place}', pp.place_name),
               '{highlight}', pp.highlight),
               '{tag}', REGEXP_REPLACE(pp.place_name, '[^0-9A-Za-z가-힣]', ''))) AS content,
           ROUND(pp.latitude + (CONV(LEFT(SHA2(CONCAT('lat-', pp.zone_name, pp.post_no), 256), 8), 16, 10)
               / 4294967296 - 0.5) * 0.0010, 7) AS moved_latitude,
           ROUND(pp.longitude + (CONV(LEFT(SHA2(CONCAT('lng-', pp.zone_name, pp.post_no), 256), 8), 16, 10)
               / 4294967296 - 0.5) * 0.0010, 7) AS moved_longitude
    FROM mock_post_place pp
    JOIN mock_template t ON t.persona = pp.persona
        AND t.category = pp.category
        AND t.template_no = pp.sentence_no MOD 4
    JOIN mock_ending e ON e.persona = pp.persona
        AND e.ending_no = (pp.sentence_no DIV 4 + pp.sentence_no MOD 4) MOD 6
),
judged AS (
    SELECT l.*,
           ST_Contains(
               z.boundary,
               ST_GeomFromText(CONCAT('POINT(', l.moved_longitude, ' ', l.moved_latitude, ')'),
                               4326, 'axis-order=long-lat')
           ) AS inside_zone
    FROM located l
    JOIN zone z ON z.zone_id = l.zone_id
)
SELECT CAST(NULL AS SIGNED) AS post_id,
       member_id,
       zone_id,
       zone_name,
       resident_type,
       persona,
       category,
       place_name,
       content,
       IF(inside_zone, moved_latitude, latitude) AS latitude,
       IF(inside_zone, moved_longitude, longitude) AS longitude,
       created_at
FROM judged;

-- ===================== 4. 저장 =====================

-- 피드는 post_id 내림차순이 최신순이므로 작성 일시 순서대로 저장한다.
INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                  status, created_at, updated_at)
SELECT member_id, resident_type, zone_id, content, latitude, longitude,
       'ACTIVE', created_at, created_at
FROM mock_post
ORDER BY created_at, zone_id, member_id;

-- 댓글·좋아요 생성에서 사용할 post_id를 채운다.
UPDATE mock_post mp
    JOIN post p ON p.member_id = mp.member_id
    AND p.zone_id = mp.zone_id
    AND p.created_at = mp.created_at
    SET mp.post_id = p.post_id;
