-- Mock 회원 120명 생성 (활동 회원 117명 + 시연 계정 3명)
-- 필요한 세션 변수
--   @mock_password_hash: 모든 Mock 회원이 함께 사용할 BCrypt 해시 (필수)
--   @mock_now: 시연 기준 일시, KST 'YYYY-MM-DD HH:MM:SS' (생략하면 현재 KST)

SET @mock_now = CAST(COALESCE(@mock_now, UTC_TIMESTAMP() + INTERVAL 9 HOUR) AS DATETIME);

-- 활동 회원: 강남구 45명, 성동구 45명, 그 외 자치구 20명, 서울 비거주 7명
INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                    zone_id, status, created_at, updated_at)
WITH RECURSIVE seq AS (
    SELECT 1 AS n
    UNION ALL
    SELECT n + 1 FROM seq WHERE n < 117
),
profile AS (
    SELECT n,
           CONCAT(
               ELT(1 + (n - 1) MOD 12, '느긋한', '부지런한', '배고픈', '산책하는', '졸린', '신나는',
                   '조용한', '용감한', '다정한', '궁금한', '반짝이는', '수줍은'),
               ELT(1 + (n - 1) DIV 12, '고양이', '너구리', '참새', '수달', '다람쥐',
                   '고래', '펭귄', '토끼', '거북이', '여우')
           ) AS nickname,
           CASE
               WHEN n <= 45 THEN '강남구'
               WHEN n <= 90 THEN '성동구'
               WHEN n <= 97 THEN '서초구'
               WHEN n <= 104 THEN '송파구'
               WHEN n <= 110 THEN '광진구'
           END AS zone_name,
           CONV(LEFT(SHA2(CONCAT('member-birth-', n), 256), 8), 16, 10) / 4294967296 AS birth_rand,
           CONV(LEFT(SHA2(CONCAT('member-gender-', n), 256), 8), 16, 10) / 4294967296 AS gender_rand,
           CONV(LEFT(SHA2(CONCAT('member-joined-', n), 256), 8), 16, 10) / 4294967296 AS joined_rand
    FROM seq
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
       DATE('1975-01-01') + INTERVAL FLOOR(m.birth_rand * 11300) DAY,
       IF(m.gender_rand < 0.5, 'MALE', 'FEMALE'),
       z.zone_id,
       'ACTIVE',
       m.joined_at,
       m.joined_at
FROM mock_member m
LEFT JOIN zone z ON z.zone_name = m.zone_name
ORDER BY m.n;

-- 시연 계정: 24시간 작성 제한에 걸리지 않도록 게시글·댓글·좋아요를 만들지 않는다.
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
