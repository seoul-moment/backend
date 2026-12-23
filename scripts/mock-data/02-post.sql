-- Mock 게시글 1,228건 생성 (강남구·성동구 각 150건, 그 외 23개 자치구 각 40건, 시연 계정 8건)
-- 01-member.sql, 02-post-place.sql, 02-post-template.sql과 같은 세션에서 실행한다.

DROP TEMPORARY TABLE IF EXISTS mock_persona_hub, mock_post_plan, mock_place_slot, mock_post_place, mock_post;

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
WHERE pick_no <= IF(zone_name IN ('강남구', '성동구'), 150, 40);

-- ===================== 2. 장소 배정 =====================

-- 모든 장소를 3번(강남구·성동구는 4번)씩 언급하고, 남는 글은 대표 장소 1~4위에 약 4:3:2:1로 나누어 순위를 만든다.
-- 같은 장소는 Zone의 게시글 번호에 고르게 퍼뜨린다. 번호는 회원 순서이므로 언급이 여러 회원에게 나뉜다.
CREATE TEMPORARY TABLE mock_place_slot AS
WITH RECURSIVE seq AS (
    SELECT 1 AS n
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 40
),
zone_post AS (
    SELECT zone_name, COUNT(*) AS post_count
    FROM mock_post_plan
    GROUP BY zone_name
),
ranked_place AS (
    SELECT p.*,
           r.popularity_rank,
           IF(p.zone_name IN ('강남구', '성동구'), 4, 3) AS base_count,
           zp.post_count - IF(p.zone_name IN ('강남구', '성동구'), 4, 3)
               * COUNT(*) OVER (PARTITION BY p.zone_name) AS extra_count
    FROM mock_place p
    JOIN zone_post zp ON zp.zone_name = p.zone_name
    LEFT JOIN mock_popular_place r ON r.place_name = p.place_name
),
place_quota AS (
    SELECT rp.*,
           base_count + CASE
               WHEN popularity_rank IS NULL THEN 0
               WHEN popularity_rank = 1
                   THEN extra_count - extra_count * 3 DIV 10 - extra_count * 2 DIV 10 - extra_count DIV 10
               ELSE extra_count * (5 - popularity_rank) DIV 10
           END AS mention_count
    FROM ranked_place rp
)
SELECT q.zone_name,
       q.category,
       q.place_name,
       q.highlight,
       q.latitude,
       q.longitude,
       ROW_NUMBER() OVER (
           PARTITION BY q.zone_name
           ORDER BY (s.n - 0.5) / q.mention_count, SHA2(CONCAT('place-', q.place_name), 256)
       ) AS slot_no
FROM place_quota q
JOIN seq s ON s.n <= q.mention_count;

CREATE TEMPORARY TABLE mock_post_place AS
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
         JOIN mock_place_slot np ON np.zone_name = pp.zone_name AND np.slot_no = pp.post_no;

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
       created_at,
       FALSE AS is_demo
FROM judged;

-- ===================== 4. 시연 계정의 게시글 =====================

-- 내가 쓴 글과 내 댓글 화면을 시연할 수 있도록 강남구와 성동구에 모두 글을 둔다.
-- 시연 중 바로 글을 쓸 수 있도록 2~5일 전 글만 만든다. (24시간 작성 제한)
INSERT INTO mock_post (member_id, zone_id, zone_name, resident_type, persona, category, place_name,
                       content, latitude, longitude, created_at, is_demo)
SELECT m.member_id,
       z.zone_id,
       z.zone_name,
       IF(m.zone_id <=> z.zone_id, 'RESIDENT', 'VISITOR'),
       d.persona,
       p.category,
       p.place_name,
       d.content,
       p.latitude,
       p.longitude,
       TIMESTAMP(DATE(@mock_now) - INTERVAL d.days_ago DAY, d.written_at),
       TRUE
FROM (
    SELECT 'demo-gangnam@mock.momentseoul.test' AS email, '별마당도서관' AS place_name, 'WORKER' AS persona,
           2 AS days_ago, '19:20:00' AS written_at,
           '저녁에 별마당도서관 들렀어요. 대형 서가 앞에서 사진 한 장 남기고 책도 조금 읽다 왔습니다. 동네에 이런 곳이 있어서 좋네요.' AS content
    UNION ALL
    SELECT 'demo-gangnam@mock.momentseoul.test', '도산공원', 'WORKER', 5, '12:30:00',
           '점심 먹고 도산공원 산책길 한 바퀴 걸었어요. 잠깐 걸었을 뿐인데 머리가 맑아지네요.'
    UNION ALL
    SELECT 'demo-gangnam@mock.momentseoul.test', '서울숲', 'WORKER', 3, '14:10:00',
           '친구 만나러 성수 온 김에 서울숲까지 걸어왔어요. 겨울 공원도 차분하고 좋네요. 근처에 들를 만한 곳 있으면 추천해 주세요!'
    UNION ALL
    SELECT 'demo-seongdong@mock.momentseoul.test', '서울숲', 'PET', 2, '09:40:00',
           '아침 공기 마시러 서울숲 한 바퀴 돌고 왔습니다. 이웃분들 산책하는 모습 보니 저까지 부지런해진 기분이에요.'
    UNION ALL
    SELECT 'demo-seongdong@mock.momentseoul.test', '뚝도시장', 'PET', 5, '18:15:00',
           '저녁거리 사러 뚝도시장 다녀왔어요. 천천히 구경하다 보니 양손이 무거워졌네요 ㅎㅎ'
    UNION ALL
    SELECT 'demo-seongdong@mock.momentseoul.test', '신사동 가로수길', 'PET', 4, '16:30:00',
           '오랜만에 신사동 가로수길 걸었어요. 편집숍 구경하다 보니 시간 가는 줄 몰랐습니다.'
    UNION ALL
    SELECT 'demo-visitor@mock.momentseoul.test', '봉은사', 'FAMILY', 3, '11:20:00',
           '서울 나들이로 봉은사에 다녀왔어요. 도심 한가운데에서 이런 풍경을 볼 수 있다니 신기하네요.'
    UNION ALL
    SELECT 'demo-visitor@mock.momentseoul.test', '연무장길 팝업거리', 'FAMILY', 2, '15:00:00',
           '성수 처음 와 봤는데 연무장길 팝업거리 구경하는 재미가 있네요. 다음에는 가족들이랑 같이 오려고요.'
) d
JOIN member m ON m.email = d.email
JOIN mock_place p ON p.place_name = d.place_name
JOIN zone z ON z.zone_name = p.zone_name;

-- ===================== 5. 저장 =====================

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

-- 약 5%는 작성 후 6시간 안에 수정한 글로 만들어 "수정됨" 표시를 확인할 수 있게 한다.
UPDATE post p
    JOIN mock_post mp ON mp.post_id = p.post_id
SET p.updated_at = p.created_at + INTERVAL 1 + FLOOR(
        CONV(LEFT(SHA2(CONCAT('post-edit-time-', mp.content), 256), 8), 16, 10) / 4294967296
            * (LEAST(TIMESTAMPDIFF(SECOND, p.created_at, @mock_now), 21600) - 1)
    ) SECOND
WHERE CONV(LEFT(SHA2(CONCAT('post-edit-', mp.content), 256), 8), 16, 10) / 4294967296 < 0.05;
