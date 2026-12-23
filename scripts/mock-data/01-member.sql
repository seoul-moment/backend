-- Mock 회원 253명 생성 (활동 회원 250명 + 시연 계정 3명)
-- 필요한 세션 변수
--   @mock_password_hash: 모든 Mock 회원이 함께 사용할 BCrypt 해시 (필수)
--   @mock_now: 시연 기준 일시, KST 'YYYY-MM-DD HH:MM:SS' (생략하면 현재 KST)

SET @mock_now = CAST(COALESCE(@mock_now, UTC_TIMESTAMP() + INTERVAL 9 HOUR) AS DATETIME);

DROP TEMPORARY TABLE IF EXISTS mock_member_plan, mock_member_persona;

-- ===================== 1. 등록 동네·페르소나별 인원 =====================

-- STUDENT: 프로 자취러 대학원생·사회초년생, LOCAL: 토박이·소상공인, FAMILY: 주말 나들이·육아맘/대디,
-- WORKER: 트렌드 민감한 직장인, PET: 취미 부자·펫팸족
-- 모든 자치구에 5개 페르소나를 1명 이상 두고, 주요 활동 거점에는 1명씩 더 둔다.
-- zone_name이 NULL이면 서울 비거주이며, 토박이(LOCAL)는 두지 않는다.
CREATE TEMPORARY TABLE mock_member_plan (
    plan_id   INT AUTO_INCREMENT PRIMARY KEY,
    zone_name VARCHAR(20) NULL,
    student   INT NOT NULL,
    local     INT NOT NULL,
    family    INT NOT NULL,
    worker    INT NOT NULL,
    pet       INT NOT NULL
);

INSERT INTO mock_member_plan (zone_name, student, local, family, worker, pet)
VALUES ('강남구', 7, 6, 7, 13, 7),
       ('성동구', 10, 6, 6, 9, 9),
       ('강동구', 1, 1, 2, 1, 2),
       ('강북구', 1, 2, 2, 1, 1),
       ('강서구', 1, 1, 2, 2, 1),
       ('관악구', 3, 1, 1, 1, 1),
       ('광진구', 2, 1, 1, 1, 2),
       ('구로구', 1, 2, 1, 2, 1),
       ('금천구', 1, 2, 1, 2, 1),
       ('노원구', 1, 1, 3, 1, 1),
       ('도봉구', 1, 2, 2, 1, 1),
       ('동대문구', 2, 2, 1, 1, 1),
       ('동작구', 2, 1, 1, 2, 1),
       ('마포구', 2, 1, 1, 1, 2),
       ('서대문구', 3, 1, 1, 1, 1),
       ('서초구', 1, 1, 1, 2, 2),
       ('성북구', 2, 1, 1, 1, 2),
       ('송파구', 1, 1, 2, 1, 2),
       ('양천구', 1, 1, 3, 1, 1),
       ('영등포구', 1, 2, 1, 2, 1),
       ('용산구', 1, 1, 2, 1, 2),
       ('은평구', 1, 1, 2, 1, 2),
       ('종로구', 1, 2, 1, 2, 1),
       ('중구', 1, 2, 1, 2, 1),
       ('중랑구', 1, 2, 2, 1, 1),
       (NULL, 3, 0, 2, 2, 2);

-- 회원별 페르소나. member_id는 회원을 저장한 뒤 채우며, 게시글 생성에서 함께 사용한다.
CREATE TEMPORARY TABLE mock_member_persona (
    member_no INT         NOT NULL PRIMARY KEY,
    member_id BIGINT      NULL,
    zone_name VARCHAR(20) NULL,
    persona   VARCHAR(10) NOT NULL
);

INSERT INTO mock_member_persona (member_no, zone_name, persona)
WITH RECURSIVE seq AS (
    SELECT 1 AS n
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 40
),
               persona_count AS (
                   SELECT p.plan_id,
                          p.zone_name,
                          k.persona_no,
                          ELT(k.persona_no, 'STUDENT', 'LOCAL', 'FAMILY', 'WORKER', 'PET') AS persona,
                          ELT(k.persona_no, p.student, p.local, p.family, p.worker, p.pet) + 0 AS member_count
                   FROM mock_member_plan p
                            JOIN (SELECT n AS persona_no FROM seq WHERE n <= 5) k
               )
SELECT ROW_NUMBER() OVER (ORDER BY pc.plan_id, pc.persona_no, s.n), pc.zone_name, pc.persona
FROM persona_count pc
         JOIN seq s ON s.n <= pc.member_count;

-- ===================== 2. 활동 회원 =====================

-- 나이는 페르소나의 연령대에 맞춘다.
INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                    zone_id, status, created_at, updated_at)
WITH profile AS (
    SELECT member_no AS n,
           zone_name,
           CONCAT(
                   ELT(1 + (member_no - 1) MOD 25, '느긋한', '부지런한', '배고픈', '산책하는', '졸린', '신나는',
                       '조용한', '용감한', '다정한', '궁금한', '반짝이는', '수줍은', '씩씩한', '엉뚱한', '포근한',
                       '명랑한', '든든한', '상냥한', '재빠른', '꼼꼼한', '유쾌한', '차분한', '설레는', '똑똑한', '향기로운'),
                   ELT(1 + (member_no - 1) DIV 25, '고양이', '너구리', '참새', '수달', '다람쥐',
                       '고래', '펭귄', '토끼', '거북이', '여우')
           ) AS nickname,
           CASE persona WHEN 'STUDENT' THEN 25 WHEN 'LOCAL' THEN 42 WHEN 'FAMILY' THEN 36
                        WHEN 'WORKER' THEN 31 ELSE 27 END AS min_age,
           CASE persona WHEN 'STUDENT' THEN 4 WHEN 'LOCAL' THEN 16 WHEN 'FAMILY' THEN 7
                        WHEN 'WORKER' THEN 5 ELSE 10 END AS age_range,
           CONV(LEFT(SHA2(CONCAT('member-birth-', member_no), 256), 8), 16, 10) / 4294967296 AS birth_rand,
           CONV(LEFT(SHA2(CONCAT('member-gender-', member_no), 256), 8), 16, 10) / 4294967296 AS gender_rand,
           CONV(LEFT(SHA2(CONCAT('member-joined-', member_no), 256), 8), 16, 10) / 4294967296 AS joined_rand
    FROM mock_member_persona
),
     mock_member AS (
         SELECT p.*,
                @mock_now - INTERVAL FLOOR((8 + joined_rand * 170) * 86400) SECOND AS joined_at
FROM profile p
    )
SELECT CONCAT('mock', LPAD(m.n, 3, '0'), '@mock.momentseoul.test'),
       m.nickname,
       @mock_password_hash,
       '/images/default-profile.png',
    DATE(@mock_now) - INTERVAL FLOOR((m.min_age + m.birth_rand * m.age_range) * 365.25) DAY,
    IF(m.gender_rand < 0.5, 'MALE', 'FEMALE'),
    z.zone_id,
    'ACTIVE',
    m.joined_at,
    m.joined_at
FROM mock_member m
    LEFT JOIN zone z ON z.zone_name = m.zone_name
ORDER BY m.n;

UPDATE mock_member_persona p
    JOIN member m ON m.email = CONCAT('mock', LPAD(p.member_no, 3, '0'), '@mock.momentseoul.test')
    SET p.member_id = m.member_id;

-- ===================== 3. 시연 계정 =====================

-- 게시글은 02-post.sql, 본인 글에 단 대댓글은 03-comment.sql에서 만든다. 좋아요는 누르지 않은 상태로 둔다.
INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                    zone_id, status, created_at, updated_at)
SELECT demo.email,
       demo.nickname,
       @mock_password_hash,
       '/images/default-profile.png',
       '1998-05-10',
       demo.gender,
       z.zone_id,
       'ACTIVE',
       @mock_now - INTERVAL 8 DAY,
    @mock_now - INTERVAL 8 DAY
FROM (
    SELECT 1 AS n, 'demo-gangnam@mock.momentseoul.test' AS email, '시연강남주민' AS nickname,
    'FEMALE' AS gender, '강남구' AS zone_name
    UNION ALL
    SELECT 2, 'demo-seongdong@mock.momentseoul.test', '시연성동주민', 'MALE', '성동구'
    UNION ALL
    SELECT 3, 'demo-visitor@mock.momentseoul.test', '시연방문객', 'FEMALE', NULL
    ) demo
    LEFT JOIN zone z ON z.zone_name = demo.zone_name
ORDER BY demo.n;
