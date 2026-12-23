-- Mock 댓글·대댓글 생성
-- 02-post.sql과 같은 세션에서 실행한다. (임시 테이블 mock_post 사용)

DROP TEMPORARY TABLE IF EXISTS mock_comment_template, mock_chosen_template, mock_comment_plan;

-- ===================== 1. 댓글 재료 =====================

-- category가 ANY인 댓글은 모든 게시글에 사용한다.
-- 실제 장소에 달리는 댓글이므로 가격·영업시간·주차 등 확인되지 않은 정보는 단정하지 않는다.
-- author_reply: 게시글 작성자의 대댓글, thanks_reply: 원 댓글 작성자의 두 번째 대댓글
CREATE TEMPORARY TABLE mock_comment_template (
    template_id  INT AUTO_INCREMENT PRIMARY KEY,
    category     VARCHAR(10)  NOT NULL,
    content      VARCHAR(200) NOT NULL,
    author_reply VARCHAR(200) NULL,
    thanks_reply VARCHAR(200) NULL
);

INSERT INTO mock_comment_template (category, content, author_reply, thanks_reply)
VALUES ('CAFE', '혹시 주차 가능한가요?', '저는 걸어가서 잘 모르겠어요. 매장에 문의해 보시는 게 정확할 것 같아요.', '감사합니다! 대중교통으로 가야겠네요.'),
       ('CAFE', '작업하러 가기에도 괜찮을까요?', '저는 잠깐 앉아 있기 좋았어요. 붐비는 시간만 피해 보세요!', '오 한번 가 봐야겠어요.'),
       ('CAFE', '어떤 메뉴 드셨어요?', '본문에 적은 메뉴예요. 저는 만족했습니다!', '저도 그걸로 먹어 볼게요 📝'),
       ('CAFE', '저도 여기 좋아해요!', '역시 다들 아시는 곳이군요 ㅎㅎ', NULL),
       ('CAFE', '이번 주말에 가 보려고요. 추천 감사해요!', NULL, NULL),
       ('CAFE', '글만 봐도 가고 싶어지는 곳이네요.', NULL, NULL),
       ('FOOD', '혼자 가도 괜찮을까요?', '저는 괜찮았어요! 바쁜 시간만 살짝 피해 보세요.', '혼밥하러 가야겠어요 ㅎㅎ'),
       ('FOOD', '아이랑 같이 가도 괜찮을까요?', '가족끼리 오신 분들도 있었어요. 자세한 건 가게에 문의해 보세요!', '가족 외식으로 가 볼게요.'),
       ('FOOD', '저도 얼마 전에 다녀왔는데 맛있었어요.', '그쵸! 저는 벌써 또 가고 싶어요.', NULL),
       ('FOOD', '저녁 늦게까지 하나요?', '영업시간은 바뀔 수 있으니 가기 전에 확인해 보시는 게 좋아요.', '확인하고 갈게요. 감사합니다!'),
       ('FOOD', '점심 메뉴 고민이었는데 덕분에 정했습니다.', NULL, NULL),
       ('FOOD', '배고플 때 보면 안 되는 글이네요 🤤', NULL, NULL),
       ('WALK', '유모차 끌고 가기에도 괜찮나요?', '제가 걸은 길은 괜찮았는데, 구간마다 다를 수 있어요.', '주말에 아기랑 가 볼게요!'),
       ('WALK', '한 바퀴 도는 데 얼마나 걸려요?', '저는 쉬엄쉬엄 걸어서 시간은 안 재 봤어요 ㅎㅎ', '저도 천천히 걸어 볼게요. 감사합니다.'),
       ('WALK', '저도 여기 산책 코스 정말 좋아해요.', '자주 오시는군요. 마주칠 수도 있겠어요 ㅎㅎ', NULL),
       ('WALK', '러닝하시는 분들도 많던가요?', '몇 분 계시더라고요. 같이 뛰는 기분이었어요!', '같이 뛰는 느낌이라 좋겠네요 🏃'),
       ('WALK', '날씨 좋은 날 꼭 가 봐야겠어요.', NULL, NULL),
       ('WALK', '덕분에 저도 오랜만에 걷고 왔어요.', NULL, NULL),
       ('CULTURE', '예약해야 들어갈 수 있나요?', '때마다 다를 수 있어서 홈페이지 확인을 추천해요.', '찾아보고 갈게요. 감사합니다!'),
       ('CULTURE', '아이랑 가도 볼만할까요?', '같이 온 가족들도 보였어요. 천천히 둘러보기 좋았습니다.', '주말에 아이랑 가 볼게요!'),
       ('CULTURE', '저도 다녀왔는데 좋더라고요.', '맞아요. 또 가고 싶어요.', NULL),
       ('CULTURE', '이런 글 올려 주셔서 감사해요. 잊고 있었어요!', NULL, NULL),
       ('CULTURE', '주말에 친구랑 가 보려고 저장했어요.', NULL, NULL),
       ('SHOPPING', '선물용으로 살 만한 것도 있나요?', '둘러보시면 마음에 드는 게 있을 거예요. 저는 한참 고민했어요 ㅎㅎ', '친구 생일 선물 보러 가야겠어요 🎁'),
       ('SHOPPING', '주말에는 사람 많겠죠?', '아무래도 주말은 붐비더라고요. 평일이 편할 것 같아요.', '평일에 시간 내 볼게요.'),
       ('SHOPPING', '저도 거기서 텅장 됐어요 😂', '들어가면 빈손으로 못 나오는 곳이죠.', NULL),
       ('SHOPPING', '구경만 해도 재미있죠.', NULL, NULL),
       ('SHOPPING', '이번 주말 코스로 저장합니다.', NULL, NULL),
       ('MARKET', '카드도 되나요?', '가게마다 다를 수 있어서 현금도 조금 챙겨 가시면 편해요.', '챙겨서 가 볼게요. 감사합니다!'),
       ('MARKET', '주말에도 사람 많나요?', '저는 조금 일찍 가서 여유로웠어요.', '저도 일찍 움직여야겠네요.'),
       ('MARKET', '시장 구경은 언제 가도 재미있죠.', '맞아요. 갈 때마다 새로워요 ㅎㅎ', NULL),
       ('MARKET', '장바구니 들고 바로 나가야겠어요.', NULL, NULL),
       ('MARKET', '저녁거리 고민이었는데 감사해요!', NULL, NULL),
       ('LIFE', '저도 이 근처 자주 다니는데 반가워요!', '반갑습니다! 동네 정보 자주 나눠요.', '좋아요. 종종 글 남길게요 😊'),
       ('LIFE', '자세한 내용은 여기 댓글로 여쭤봐도 될까요?', '네, 편하게 남겨 주세요!', '감사합니다. 정리해서 다시 남길게요!'),
       ('LIFE', '저도 궁금했던 내용이에요.', '새로 알게 되는 거 있으면 또 공유할게요!', NULL),
       ('LIFE', '관심 있어요! 나중에 다시 보려고 댓글 남깁니다.', NULL, NULL),
       ('LIFE', '이웃분들이 많이 보셨으면 좋겠네요.', NULL, NULL),
       ('ANY', '글 잘 봤습니다!', NULL, NULL),
       ('ANY', '이런 동네 소식 정말 좋아요.', '저도 다른 분들 글 보면서 많이 배워요!', NULL),
       ('ANY', '저도 방금 근처 지나왔는데 반갑네요 ㅎㅎ', NULL, NULL),
       ('ANY', '다음 글도 기다릴게요!', '감사합니다. 또 올릴게요 🙌', NULL);

-- ===================== 2. 댓글 배정 =====================

-- 게시글마다 0~8건을 배정한다. 최근 글일수록 댓글이 쌓일 시간이 짧으므로 10분당 1건으로 제한한다.
-- 시연 계정의 글에는 4건 이상 배정한다.
-- 한 게시글 안에서는 같은 회원이나 같은 문장이 원 댓글로 두 번 나오지 않는다.
CREATE TEMPORARY TABLE mock_chosen_template AS
SELECT mp.post_id,
       t.content,
       t.author_reply,
       t.thanks_reply,
       ROW_NUMBER() OVER (
           PARTITION BY mp.post_id
           ORDER BY SHA2(CONCAT('template-', mp.content, t.template_id), 256)
       ) AS comment_no
FROM mock_post mp
         JOIN mock_comment_template t ON t.category IN (mp.category, 'ANY');

CREATE TEMPORARY TABLE mock_comment_plan AS
WITH commented_post AS (
    SELECT post_id,
           member_id AS author_id,
           resident_type AS author_resident_type,
           zone_id,
           created_at AS post_created_at,
           content AS seed,
           TIMESTAMPDIFF(SECOND, created_at, @mock_now) AS post_age,
           GREATEST(
               POW(CONV(LEFT(SHA2(CONCAT('comment-count-', content), 256), 8), 16, 10) / 4294967296, 1.5),
               IF(is_demo, 0.5, 0)
           ) AS popularity
    FROM mock_post
),
candidate AS (
    SELECT cp.*,
           m.member_id AS commenter_id,
           m.nickname AS commenter_nickname,
           IF(m.zone_id <=> cp.zone_id, 'RESIDENT', 'VISITOR') AS commenter_resident_type,
           SHA2(CONCAT('commenter-', cp.seed, m.email), 256) AS pick_hash
    FROM commented_post cp
    JOIN member m ON m.member_id <> cp.author_id
    WHERE m.email LIKE 'mock%@mock.momentseoul.test'
),
picked AS (
    SELECT c.*,
           ROW_NUMBER() OVER (PARTITION BY c.post_id, c.commenter_resident_type ORDER BY c.pick_hash) AS pick_no
    FROM candidate c
),
-- 자치구별 회원 수와 관계없이 원 댓글의 약 65%를 해당 자치구 주민이 작성하도록 주민과 방문객을 섞는다.
commenter AS (
    SELECT p.*,
           ROW_NUMBER() OVER (
               PARTITION BY p.post_id
               ORDER BY (p.pick_no - CONV(LEFT(p.pick_hash, 8), 16, 10) / 4294967296)
                            / IF(p.commenter_resident_type = 'RESIDENT', 0.6, 0.4),
                        p.pick_hash
           ) AS comment_no
    FROM picked p
),
root_comment AS (
    SELECT c.post_id,
           c.author_id,
           c.author_resident_type,
           c.commenter_id,
           c.commenter_resident_type,
           c.commenter_nickname,
           c.seed,
           t.content,
           t.author_reply,
           t.thanks_reply,
           c.post_created_at + INTERVAL FLOOR(
               POW(CONV(LEFT(SHA2(CONCAT('comment-time-', c.seed, c.comment_no), 256), 8), 16, 10) / 4294967296, 2)
               * LEAST(c.post_age, 129600)
           ) SECOND AS created_at,
           CONV(LEFT(SHA2(CONCAT('reply-', c.seed, c.comment_no), 256), 8), 16, 10) / 4294967296 AS reply_rand,
           CONV(LEFT(SHA2(CONCAT('reply-time-', c.seed, c.comment_no), 256), 8), 16, 10) / 4294967296 AS reply_time_rand
    FROM commenter c
    JOIN mock_chosen_template t ON t.post_id = c.post_id AND t.comment_no = c.comment_no
    WHERE c.comment_no <= LEAST(FLOOR(c.popularity * 9), c.post_age DIV 600)
),
replied AS (
    SELECT r.*,
           r.created_at + INTERVAL FLOOR(
               r.reply_time_rand * LEAST(TIMESTAMPDIFF(SECOND, r.created_at, @mock_now), 21600)
           ) SECOND AS reply_created_at
    FROM root_comment r
)
SELECT post_id,
       author_id,
       author_resident_type,
       commenter_id,
       commenter_resident_type,
       content,
       created_at,
       IF(reply_rand < 0.75, author_reply, NULL) AS author_reply,
       reply_created_at,
       IF(reply_rand < 0.45 AND author_reply IS NOT NULL, thanks_reply, NULL) AS thanks_reply,
       reply_created_at + INTERVAL FLOOR(
    reply_time_rand * LEAST(TIMESTAMPDIFF(SECOND, reply_created_at, @mock_now), 10800)
    ) SECOND AS thanks_created_at
FROM replied;

-- ===================== 3. 저장 =====================

-- 원 댓글
INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
SELECT post_id, commenter_id, commenter_resident_type, NULL, content, 'ACTIVE', created_at, created_at
FROM mock_comment_plan
ORDER BY created_at, post_id, commenter_id;

-- 게시글 작성자의 대댓글
INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
SELECT cp.post_id, cp.author_id, cp.author_resident_type, c.comment_id, cp.author_reply, 'ACTIVE',
       cp.reply_created_at, cp.reply_created_at
FROM mock_comment_plan cp
         JOIN comment c ON c.post_id = cp.post_id
    AND c.member_id = cp.commenter_id
    AND c.parent_comment_id IS NULL
WHERE cp.author_reply IS NOT NULL
ORDER BY cp.reply_created_at, c.comment_id;

-- 원 댓글 작성자의 답글: 대댓글에 단 답글도 parent_comment_id는 원 댓글로 저장한다. (depth 1)
INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
SELECT cp.post_id, cp.commenter_id, cp.commenter_resident_type, c.comment_id, CONCAT('@', author.nickname, ' ', cp.thanks_reply), 'ACTIVE',
       cp.thanks_created_at, cp.thanks_created_at
FROM mock_comment_plan cp
         JOIN comment c ON c.post_id = cp.post_id
    AND c.member_id = cp.commenter_id
    AND c.parent_comment_id IS NULL
         JOIN member author ON author.member_id = cp.author_id
WHERE cp.thanks_reply IS NOT NULL
ORDER BY cp.thanks_created_at, c.comment_id;

-- ===================== 4. 수정 일시 =====================

-- 약 4%는 작성 후 1시간 안에 수정한 댓글로 만들어 "수정됨" 표시를 확인할 수 있게 한다.
UPDATE comment c
    JOIN mock_post mp ON mp.post_id = c.post_id
    JOIN member m ON m.member_id = c.member_id
SET c.updated_at = c.created_at + INTERVAL 1 + FLOOR(
        CONV(LEFT(SHA2(CONCAT('comment-edit-time-', mp.content, m.email, c.content), 256), 8), 16, 10) / 4294967296
            * (LEAST(TIMESTAMPDIFF(SECOND, c.created_at, @mock_now), 3600) - 1)
    ) SECOND
WHERE c.created_at < @mock_now
  AND CONV(LEFT(SHA2(CONCAT('comment-edit-', mp.content, m.email, c.content), 256), 8), 16, 10) / 4294967296 < 0.04;
