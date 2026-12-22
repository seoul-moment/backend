-- Mock 게시글 300건 생성 (강남구 150건, 성동구 150건)
-- 01-member.sql과 같은 세션에서 실행한다.

DROP TEMPORARY TABLE IF EXISTS mock_place, mock_opening, mock_closing, mock_post_plan, mock_post;

-- ===================== 1. 문장 재료 =====================

CREATE TEMPORARY TABLE mock_place (
    zone_name  VARCHAR(20) NOT NULL,
    category   VARCHAR(10) NOT NULL,
    place_name VARCHAR(30) NOT NULL,
    latitude   DOUBLE      NOT NULL,
    longitude  DOUBLE      NOT NULL
);

INSERT INTO mock_place (zone_name, category, place_name, latitude, longitude)
VALUES ('강남구', 'CAFE', '도산공원', 37.5244, 127.0353),
       ('강남구', 'CAFE', '신사동 가로수길', 37.5205, 127.0230),
       ('강남구', 'CAFE', '선릉역', 37.5045, 127.0490),
       ('강남구', 'CAFE', '한티역', 37.4962, 127.0529),
       ('강남구', 'CAFE', '청담동', 37.5245, 127.0470),
       ('강남구', 'FOOD', '강남역', 37.4990, 127.0300),
       ('강남구', 'FOOD', '역삼역', 37.5006, 127.0364),
       ('강남구', 'FOOD', '학동역', 37.5142, 127.0317),
       ('강남구', 'FOOD', '삼성역', 37.5088, 127.0600),
       ('강남구', 'FOOD', '수서역', 37.4874, 127.1010),
       ('강남구', 'WALK', '양재천', 37.4905, 127.0560),
       ('강남구', 'WALK', '선정릉', 37.5088, 127.0470),
       ('강남구', 'WALK', '대모산', 37.4750, 127.0790),
       ('강남구', 'WALK', '도산공원', 37.5244, 127.0353),
       ('강남구', 'CULTURE', '코엑스', 37.5118, 127.0592),
       ('강남구', 'CULTURE', '청담동', 37.5245, 127.0470),
       ('강남구', 'CULTURE', '신사동 가로수길', 37.5205, 127.0230),
       ('강남구', 'SHOPPING', '코엑스', 37.5118, 127.0592),
       ('강남구', 'SHOPPING', '압구정로데오', 37.5273, 127.0405),
       ('강남구', 'SHOPPING', '강남역', 37.4990, 127.0300),
       ('강남구', 'LIFE', '대치동', 37.4945, 127.0625),
       ('강남구', 'LIFE', '개포동', 37.4830, 127.0600),
       ('강남구', 'LIFE', '일원동', 37.4840, 127.0850),
       ('강남구', 'LIFE', '역삼역', 37.5006, 127.0364),
       ('성동구', 'CAFE', '서울숲역', 37.5436, 127.0447),
       ('성동구', 'CAFE', '성수동 연무장길', 37.5425, 127.0570),
       ('성동구', 'CAFE', '뚝섬역', 37.5472, 127.0474),
       ('성동구', 'CAFE', '금호동', 37.5480, 127.0220),
       ('성동구', 'CAFE', '송정동', 37.5530, 127.0680),
       ('성동구', 'FOOD', '왕십리역', 37.5613, 127.0385),
       ('성동구', 'FOOD', '성수역', 37.5446, 127.0560),
       ('성동구', 'FOOD', '마장동', 37.5660, 127.0430),
       ('성동구', 'FOOD', '행당동', 37.5575, 127.0300),
       ('성동구', 'FOOD', '신금호역', 37.5547, 127.0205),
       ('성동구', 'WALK', '서울숲', 37.5444, 127.0374),
       ('성동구', 'WALK', '응봉산', 37.5485, 127.0300),
       ('성동구', 'WALK', '중랑천', 37.5560, 127.0480),
       ('성동구', 'WALK', '살곶이다리', 37.5550, 127.0460),
       ('성동구', 'CULTURE', '성수동 연무장길', 37.5425, 127.0570),
       ('성동구', 'CULTURE', '서울숲역', 37.5436, 127.0447),
       ('성동구', 'CULTURE', '성수역', 37.5446, 127.0560),
       ('성동구', 'SHOPPING', '성수동 연무장길', 37.5425, 127.0570),
       ('성동구', 'SHOPPING', '왕십리역', 37.5613, 127.0385),
       ('성동구', 'SHOPPING', '뚝섬역', 37.5472, 127.0474),
       ('성동구', 'LIFE', '옥수동', 37.5410, 127.0170),
       ('성동구', 'LIFE', '용답동', 37.5640, 127.0550),
       ('성동구', 'LIFE', '상왕십리역', 37.5643, 127.0270),
       ('성동구', 'LIFE', '행당동', 37.5575, 127.0300);

-- 게시글 본문 = 첫 문장({place}를 장소명으로 치환) + 마무리 문장
CREATE TEMPORARY TABLE mock_opening (
    opening_id INT AUTO_INCREMENT PRIMARY KEY,
    category   VARCHAR(10)  NOT NULL,
    content    VARCHAR(200) NOT NULL
);

INSERT INTO mock_opening (category, content)
VALUES ('CAFE', '{place} 근처 골목에 있는 작은 카페에 들렀어요.'),
       ('CAFE', '작업할 곳을 찾다가 {place} 쪽 카페에 자리 잡았습니다.'),
       ('CAFE', '{place}에서 걸어서 5분 거리에 있는 로스터리에 다녀왔어요.'),
       ('CAFE', '친구랑 {place} 근처에서 디저트 먹고 왔어요.'),
       ('CAFE', '{place} 쪽 베이커리 카페에 드디어 가 봤습니다.'),
       ('CAFE', '{place} 근처에서 카페 찾으시는 분께 추천하고 싶은 곳이 있어요.'),
       ('CAFE', '비는 시간에 {place} 근처 2층 카페에서 쉬다 갑니다.'),
       ('CAFE', '{place} 갈 때마다 들르는 단골 카페가 생겼어요.'),
       ('CAFE', '혼자 {place} 근처 카페 투어 중입니다. 오늘 두 번째 집이 마음에 들었어요.'),
       ('CAFE', '{place} 근처 브런치 카페에서 느긋하게 시간 보냈어요.'),
       ('FOOD', '{place} 근처에서 칼국수 한 그릇 했습니다.'),
       ('FOOD', '회사 동료들이랑 {place} 쪽 고깃집에 다녀왔어요.'),
       ('FOOD', '{place} 뒷골목에 있는 백반집, 왜 이제 알았을까요.'),
       ('FOOD', '혼밥할 곳 찾다가 {place} 근처 덮밥집에 들어갔는데 대만족이에요.'),
       ('FOOD', '{place}에서 약속 있을 때 항상 가는 국밥집이 있어요.'),
       ('FOOD', '{place} 근처 분식집에서 떡볶이랑 김밥 먹었습니다.'),
       ('FOOD', '부모님 모시고 {place} 쪽 한정식집에 다녀왔어요.'),
       ('FOOD', '{place} 근처에서 쌀국수 먹고 속이 확 풀렸어요.'),
       ('FOOD', '{place} 쪽에서 파스타 맛집을 하나 발견했습니다.'),
       ('FOOD', '친구 추천으로 {place} 근처 돈가스집에 가 봤어요.'),
       ('WALK', '{place} 근처를 한 시간 정도 걸었어요.'),
       ('WALK', '퇴근하고 {place}에서 가볍게 러닝했습니다.'),
       ('WALK', '강아지랑 {place}에 산책 나왔어요.'),
       ('WALK', '머리 식히고 싶을 때는 {place}만 한 곳이 없네요.'),
       ('WALK', '아이랑 {place}에 나들이 다녀왔습니다.'),
       ('WALK', '{place}에서 사진 찍기 좋은 자리를 찾았어요.'),
       ('WALK', '이어폰 꽂고 {place} 한 바퀴 돌고 왔습니다.'),
       ('WALK', '이사 오고 처음으로 {place}에 가 봤어요.'),
       ('WALK', '점심 먹고 소화시킬 겸 {place}에 들렀습니다.'),
       ('WALK', '오랜만에 {place}에 갔는데 여전히 좋네요.'),
       ('CULTURE', '{place} 근처에서 열린 작은 전시를 보고 왔어요.'),
       ('CULTURE', '{place} 쪽 팝업 스토어에 다녀왔습니다.'),
       ('CULTURE', '주말에 뭐 할지 고민하다가 {place} 근처 갤러리에 들렀어요.'),
       ('CULTURE', '{place} 근처에서 원데이 클래스 들었어요.'),
       ('CULTURE', '{place} 쪽에서 사진전을 하길래 구경했습니다.'),
       ('CULTURE', '친구 따라 {place} 근처 독립 서점에 가 봤어요.'),
       ('CULTURE', '{place} 근처 공방에서 하는 작품전을 구경했어요.'),
       ('CULTURE', '데이트 코스로 {place} 근처 전시 공간 추천합니다.'),
       ('CULTURE', '{place} 근처에서 일러스트 전시를 보고 엽서도 사 왔어요.'),
       ('CULTURE', '혼자 {place} 쪽 전시 보러 갔다가 두 시간이나 있었네요.'),
       ('SHOPPING', '{place} 근처 편집숍 구경하고 왔어요.'),
       ('SHOPPING', '선물 고르러 {place}에 다녀왔습니다.'),
       ('SHOPPING', '{place} 쪽 소품숍에서 귀여운 컵을 샀어요.'),
       ('SHOPPING', '운동화 사러 {place}에 갔다가 구경만 실컷 했네요.'),
       ('SHOPPING', '{place} 근처에서 빈티지 옷가게를 발견했어요.'),
       ('SHOPPING', '비 올 때 쇼핑하러 {place}에 가는 편인데 오늘도 만족입니다.'),
       ('SHOPPING', '{place} 근처 문구점에서 다이어리 용품 잔뜩 샀어요.'),
       ('SHOPPING', '동생이랑 {place}에서 아이쇼핑하고 왔습니다.'),
       ('SHOPPING', '{place} 쪽 향수 가게에서 시향하고 왔어요.'),
       ('SHOPPING', '집들이 선물 찾다가 {place} 근처 그릇 가게에 들렀어요.'),
       ('LIFE', '{place} 근처 도서관에서 공부하고 왔어요.'),
       ('LIFE', '{place} 근처 반찬 가게에 처음 가 봤어요.'),
       ('LIFE', '{place} 근처 세탁소에 이불 맡기고 왔습니다.'),
       ('LIFE', '{place} 쪽 헬스장 상담받고 왔어요.'),
       ('LIFE', '{place} 근처 시장에서 장 보고 왔습니다.'),
       ('LIFE', '{place} 근처 스터디카페에 등록하고 왔어요.'),
       ('LIFE', '{place} 근처 미용실에서 머리 자르고 왔어요.'),
       ('LIFE', '{place} 쪽에서 자전거 수리할 곳을 찾았습니다.'),
       ('LIFE', '{place} 근처에서 늦게까지 하는 약국을 알아 뒀어요.'),
       ('LIFE', '{place} 근처 동네 빵집에서 식빵 사는 게 낙이에요.');

CREATE TEMPORARY TABLE mock_closing (
    category   VARCHAR(10)  NOT NULL,
    closing_no INT          NOT NULL,
    content    VARCHAR(200) NOT NULL,
    PRIMARY KEY (category, closing_no)
);

INSERT INTO mock_closing (category, closing_no, content)
VALUES ('CAFE', 0, '창가 자리가 넓고 콘센트도 넉넉해서 노트북 펴기 좋았어요.'),
       ('CAFE', 1, '라테가 고소하고 많이 달지 않아서 제 취향이었습니다.'),
       ('CAFE', 2, '주말 오후에는 웨이팅이 있다고 하니 오전에 가는 걸 추천해요.'),
       ('CAFE', 3, '조용한 분위기라 책 읽기에도 딱 좋았어요.'),
       ('CAFE', 4, '소금빵이 금방 품절되니까 일찍 가시는 게 좋아요 🥐'),
       ('CAFE', 5, '디카페인 메뉴도 있어서 저녁에 가도 부담 없겠더라고요.'),
       ('FOOD', 0, '양이 넉넉해서 든든하게 먹었습니다 😋'),
       ('FOOD', 1, '점심시간에는 줄이 기니까 조금 일찍 가는 게 좋아요.'),
       ('FOOD', 2, '간이 세지 않아서 끝까지 맛있게 먹었어요.'),
       ('FOOD', 3, '사장님이 친절하셔서 기분 좋게 먹고 나왔습니다.'),
       ('FOOD', 4, '가격도 이 동네치고 괜찮아서 자주 갈 것 같아요.'),
       ('FOOD', 5, '밑반찬까지 맛있어서 다음에는 가족이랑 다시 가려고요.'),
       ('WALK', 0, '사람이 많지 않아서 여유롭게 걸을 수 있었어요.'),
       ('WALK', 1, '벤치가 군데군데 있어서 쉬어 가기도 좋아요.'),
       ('WALK', 2, '해 질 무렵 풍경이 정말 예쁩니다 🌇'),
       ('WALK', 3, '바람이 꽤 부니까 겉옷 하나 챙기시는 걸 추천해요.'),
       ('WALK', 4, '돌아오는 길에 따뜻한 커피까지 마시니 완벽한 하루였어요.'),
       ('WALK', 5, '편한 신발 신고 가면 한 바퀴 금방 돕니다.'),
       ('CULTURE', 0, '규모는 크지 않지만 볼거리가 알찼어요.'),
       ('CULTURE', 1, '평일이라 한산해서 천천히 볼 수 있었습니다.'),
       ('CULTURE', 2, '포토존이 잘 되어 있어서 사진을 많이 남겼어요 📸'),
       ('CULTURE', 3, '생각보다 재미있어서 주변에도 추천하고 있어요.'),
       ('CULTURE', 4, '사람이 몰리는 시간은 피해서 가는 걸 추천합니다.'),
       ('CULTURE', 5, '끝나고 근처에서 밥까지 먹으니 반나절 코스로 딱이에요.'),
       ('SHOPPING', 0, '생각보다 종류가 다양해서 구경하는 재미가 있었어요.'),
       ('SHOPPING', 1, '할인하는 제품도 있으니 관심 있으면 들러 보세요.'),
       ('SHOPPING', 2, '주말에는 붐비니까 평일 낮이 훨씬 편해요.'),
       ('SHOPPING', 3, '직원분이 친절하게 설명해 주셔서 좋았습니다.'),
       ('SHOPPING', 4, '결국 계획에 없던 것까지 사 버렸네요 😂'),
       ('SHOPPING', 5, '근처에 카페도 많아서 쉬엄쉬엄 돌아보기 좋아요.'),
       ('LIFE', 0, '이 동네 살수록 편한 것 같아요.'),
       ('LIFE', 1, '혹시 비슷한 정보 찾는 분께 도움이 되면 좋겠습니다.'),
       ('LIFE', 2, '다른 분들은 어디 이용하시는지도 궁금해요.'),
       ('LIFE', 3, '근처에 추천할 만한 밥집 있으면 댓글로 알려 주세요!'),
       ('LIFE', 4, '저녁 시간에는 조금 붐비니 참고하세요.'),
       ('LIFE', 5, '동네 분들 덕분에 하나씩 알아 가는 중이에요 🙌');

-- ===================== 2. 작성자·작성 일시 배정 =====================

-- 회원·Zone마다 하루 1건씩 최대 7건의 후보를 만들고, 후보끼리 24시간 이상 벌린다.
-- 새벽(1~6시대) 후보는 제외하고, 주민이 방문객보다 자주 작성하도록 가중치를 준다.
CREATE TEMPORARY TABLE mock_post_plan AS
WITH RECURSIVE day_offset AS (
    SELECT 0 AS days_ago
    UNION ALL
    SELECT days_ago + 1 FROM day_offset WHERE days_ago < 6
),
writer AS (
    SELECT m.member_id,
           z.zone_id,
           z.zone_name,
           IF(m.zone_id <=> z.zone_id, 'RESIDENT', 'VISITOR') AS resident_type,
           CONCAT(m.email, '-', z.zone_name) AS seed,
           CONV(LEFT(SHA2(CONCAT('post-base-', m.email, z.zone_name), 256), 8), 16, 10) / 4294967296 AS base_rand,
           CONV(LEFT(SHA2(CONCAT('post-gap-', m.email, z.zone_name), 256), 8), 16, 10) / 4294967296 AS gap_rand
    FROM member m
    JOIN zone z ON z.zone_name IN ('강남구', '성동구')
    WHERE m.email LIKE 'mock%@mock.momentseoul.test'
),
candidate AS (
    SELECT w.*,
           d.days_ago,
           @mock_now - INTERVAL (
               60 + FLOOR(w.base_rand * 82000) + d.days_ago * (86400 + FLOOR(w.gap_rand * 600))
           ) SECOND AS created_at
    FROM writer w
    CROSS JOIN day_offset d
),
picked AS (
    SELECT c.*,
           ROW_NUMBER() OVER (
               PARTITION BY c.zone_id
               ORDER BY CONV(LEFT(SHA2(CONCAT('post-pick-', c.seed, c.days_ago), 256), 8), 16, 10)
                        * IF(c.resident_type = 'RESIDENT', 1, 3)
           ) AS pick_no
    FROM candidate c
    WHERE HOUR(c.created_at) NOT BETWEEN 1 AND 6
)
SELECT member_id,
       zone_id,
       zone_name,
       resident_type,
       created_at,
       ROW_NUMBER() OVER (PARTITION BY zone_id ORDER BY created_at, member_id) AS post_no
FROM picked
WHERE pick_no <= 150;

-- ===================== 3. 본문·작성 위치 배정 =====================

-- 모든 첫 문장을 한 번씩 쓴 뒤 다음 장소로 넘어가, 비슷한 글이 피드에 연달아 나오지 않게 한다.
-- 작성 위치는 장소 좌표에서 최대 약 60m 이동하며, Zone 경계를 벗어나면 장소 좌표를 그대로 쓴다.
CREATE TEMPORARY TABLE mock_post AS
WITH combination AS (
    SELECT p.zone_name,
           p.category,
           p.place_name,
           p.latitude,
           p.longitude,
           o.opening_id,
           o.content AS opening,
           ROW_NUMBER() OVER (
               PARTITION BY p.zone_name, o.opening_id
               ORDER BY SHA2(CONCAT('place-', p.zone_name, p.place_name, o.opening_id), 256)
           ) AS cycle_no
    FROM mock_place p
    JOIN mock_opening o ON o.category = p.category
),
body AS (
    SELECT c.zone_name,
           c.category,
           c.latitude,
           c.longitude,
           CONCAT(REPLACE(c.opening, '{place}', c.place_name), ' ', cl.content) AS content,
           ROW_NUMBER() OVER (
               PARTITION BY c.zone_name
               ORDER BY c.cycle_no, SHA2(CONCAT('body-', c.zone_name, c.cycle_no, c.opening_id), 256)
           ) AS post_no
    FROM combination c
    JOIN mock_closing cl ON cl.category = c.category
        AND cl.closing_no = (c.opening_id + c.cycle_no) MOD 6
),
located AS (
    SELECT pp.member_id,
           pp.zone_id,
           pp.resident_type,
           pp.created_at,
           b.category,
           b.content,
           b.latitude AS place_latitude,
           b.longitude AS place_longitude,
           ROUND(b.latitude + (CONV(LEFT(SHA2(CONCAT('lat-', pp.zone_name, pp.post_no), 256), 8), 16, 10)
               / 4294967296 - 0.5) * 0.0010, 7) AS moved_latitude,
           ROUND(b.longitude + (CONV(LEFT(SHA2(CONCAT('lng-', pp.zone_name, pp.post_no), 256), 8), 16, 10)
               / 4294967296 - 0.5) * 0.0010, 7) AS moved_longitude
    FROM mock_post_plan pp
    JOIN body b ON b.zone_name = pp.zone_name AND b.post_no = pp.post_no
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
       resident_type,
       category,
       content,
       IF(inside_zone, moved_latitude, place_latitude) AS latitude,
       IF(inside_zone, moved_longitude, place_longitude) AS longitude,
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
