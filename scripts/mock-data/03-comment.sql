-- Mock 댓글·대댓글 생성
-- 02-post.sql과 같은 세션에서 실행한다. (임시 테이블 mock_post 사용)

DROP TEMPORARY TABLE IF EXISTS mock_comment_template, mock_chosen_template, mock_comment_plan;

-- ===================== 1. 댓글 재료 =====================

-- category가 ANY인 댓글은 모든 게시글에 사용한다.
-- author_reply: 게시글 작성자의 대댓글, thanks_reply: 원 댓글 작성자의 두 번째 대댓글
CREATE TEMPORARY TABLE mock_comment_template (
    template_id  INT AUTO_INCREMENT PRIMARY KEY,
    category     VARCHAR(10)  NOT NULL,
    content      VARCHAR(200) NOT NULL,
    author_reply VARCHAR(200) NULL,
    thanks_reply VARCHAR(200) NULL
);

INSERT INTO mock_comment_template (category, content, author_reply, thanks_reply)
VALUES ('CAFE', '혹시 주차 가능한가요?', '전용 주차장은 못 봤어요. 근처 공영주차장 이용하시는 게 편할 것 같아요.', '감사합니다! 대중교통으로 가야겠네요.'),
       ('CAFE', '콘센트 자리 많나요? 작업하러 가고 싶어요.', '벽 쪽 자리에 대부분 있었어요!', '오 바로 가 봐야겠어요.'),
       ('CAFE', '여기 디저트도 맛있나요?', '저는 치즈케이크 먹었는데 꾸덕하고 맛있었어요.', '치즈케이크 메모해 둘게요 📝'),
       ('CAFE', '저도 여기 자주 가요. 오전이 제일 한산하더라고요.', '역시 오전이군요. 다음엔 일찍 가 볼게요!', NULL),
       ('CAFE', '강아지 동반도 되는지 아시나요?', '테라스 자리는 가능하다고 안내문에 있었어요.', '강아지랑 같이 가 볼게요 🐶'),
       ('CAFE', '커피 산미 있는 편인가요?', '고소한 쪽이랑 산미 있는 쪽 중에 고를 수 있어요.', NULL),
       ('CAFE', '이번 주말에 가 보려고요. 추천 감사해요!', NULL, NULL),
       ('CAFE', '글만 봐도 가고 싶어지는 곳이네요.', NULL, NULL),
       ('FOOD', '웨이팅 얼마나 하셨어요?', '저는 15분 정도 기다렸어요. 회전이 빠른 편이에요.', '그 정도면 기다릴 만하네요!'),
       ('FOOD', '1인분도 주문되나요?', '네, 혼자 오신 분들도 꽤 있었어요.', '혼밥하러 가야겠어요 ㅎㅎ'),
       ('FOOD', '가격대가 어느 정도예요?', '1인당 만 원대 초중반 정도였어요.', '생각보다 괜찮네요. 감사합니다!'),
       ('FOOD', '아이랑 같이 가도 괜찮을까요?', '아기 의자도 있고 맵지 않은 메뉴도 있었어요.', '가족 외식으로 가 볼게요.'),
       ('FOOD', '저도 어제 다녀왔는데 진짜 맛있었어요.', '그쵸! 저는 벌써 또 가고 싶어요.', NULL),
       ('FOOD', '저녁 늦게까지 하나요?', '밤 9시쯤 마지막 주문 받는다고 하셨어요.', '퇴근하고도 갈 수 있겠네요.'),
       ('FOOD', '점심 메뉴 고민이었는데 여기로 정했습니다.', NULL, NULL),
       ('FOOD', '배고플 때 보면 안 되는 글이네요 🤤', NULL, NULL),
       ('WALK', '유모차 끌고 가기에도 괜찮나요?', '큰길 쪽은 평평해서 괜찮았어요.', '주말에 아기랑 가 볼게요!'),
       ('WALK', '밤에도 어둡지 않나요?', '가로등이 있어서 저녁까지는 괜찮아요. 너무 늦은 시간은 피하세요.', NULL),
       ('WALK', '한 바퀴 도는 데 얼마나 걸려요?', '천천히 걸어서 40분 정도 걸렸어요.', '딱 적당하네요. 감사합니다.'),
       ('WALK', '저도 여기 산책 코스 정말 좋아해요.', '자주 오시는군요. 마주칠 수도 있겠어요 ㅎㅎ', NULL),
       ('WALK', '근처에 화장실 있나요?', '입구 쪽에 공중화장실 있어요.', '중요한 정보 감사합니다!'),
       ('WALK', '러닝하시는 분들도 많던가요?', '저녁 시간대에 꽤 많았어요.', '같이 뛰는 느낌이라 좋겠네요 🏃'),
       ('WALK', '날씨 좋은 날 꼭 가 봐야겠어요.', NULL, NULL),
       ('WALK', '덕분에 저도 오랜만에 걷고 왔어요.', NULL, NULL),
       ('CULTURE', '예약해야 들어갈 수 있나요?', '저는 현장에서 바로 들어갔어요.', '그럼 퇴근길에 들러 볼게요.'),
       ('CULTURE', '입장료 있나요?', '무료였어요! 부담 없이 다녀오세요.', '무료라니 최고네요 👍'),
       ('CULTURE', '언제까지 하는지 아시나요?', '이번 달 말까지라고 적혀 있었어요.', '늦기 전에 가야겠어요.'),
       ('CULTURE', '둘러보는 데 얼마나 걸리셨어요?', '천천히 봐도 한 시간이면 충분해요.', NULL),
       ('CULTURE', '저도 다녀왔는데 구성이 좋더라고요.', '맞아요. 마지막 공간이 특히 좋았어요.', NULL),
       ('CULTURE', '이런 소식 올려 주셔서 감사해요. 몰랐어요!', NULL, NULL),
       ('CULTURE', '주말에 친구랑 가 보려고 저장했어요.', NULL, NULL),
       ('SHOPPING', '선물용으로 살 만한 것도 있나요?', '만 원대 소품이 많아서 선물 고르기 좋아요.', '친구 생일 선물 보러 가야겠어요 🎁'),
       ('SHOPPING', '교환도 잘해 주나요?', '영수증 있으면 일주일 안에 가능하다고 하셨어요.', '친절한 답변 감사합니다.'),
       ('SHOPPING', '남자 옷도 있어요?', '네, 절반 정도는 남녀 공용이었어요.', NULL),
       ('SHOPPING', '몇 시에 문 여는지 아세요?', '오전 11시쯤 여는 것 같아요.', '시간 맞춰서 가 볼게요.'),
       ('SHOPPING', '저도 거기서 텅장 됐어요 😂', '들어가면 빈손으로 못 나오는 곳이죠.', NULL),
       ('SHOPPING', '구경만 해도 재미있죠.', NULL, NULL),
       ('SHOPPING', '이번 주말 코스로 저장합니다.', NULL, NULL),
       ('LIFE', '저도 이 근처 사는데 반가워요!', '반갑습니다! 동네 정보 자주 나눠요.', '좋아요. 종종 글 남길게요 😊'),
       ('LIFE', '가격은 어느 정도였나요?', '다른 곳이랑 비슷하거나 조금 저렴했어요.', '참고할게요. 감사합니다.'),
       ('LIFE', '주말에도 여나요?', '토요일은 열고 일요일은 쉬는 것 같아요.', '헛걸음할 뻔했네요. 감사해요!'),
       ('LIFE', '저도 거기 이용하는데 만족해요.', '역시 동네 분들이 아시는 곳이군요.', NULL),
       ('LIFE', '이사 갈까 고민 중인데 동네 분위기 어때요?', '밤에도 조용한 편이라 만족하고 있어요.', '큰 도움이 됐어요!'),
       ('LIFE', '유용한 정보 감사합니다.', NULL, NULL),
       ('LIFE', '마침 찾고 있던 정보예요.', NULL, NULL),
       ('ANY', '좋은 정보 감사합니다!', NULL, NULL),
       ('ANY', '오 근처인데 몰랐어요. 가 볼게요!', '꼭 가 보세요. 후회 안 하실 거예요!', NULL),
       ('ANY', '정확한 위치가 어디쯤인가요?', '큰길에서 골목으로 한 블록 들어가면 바로 보여요.', '찾아가 볼게요. 감사합니다!'),
       ('ANY', '지금 사람 많은가요?', '제가 있을 때는 한산한 편이었어요.', '그럼 지금 출발합니다 🚶'),
       ('ANY', '저도 방금 근처 지나왔는데 반갑네요 ㅎㅎ', NULL, NULL),
       ('ANY', '저장해 두고 다음에 가 봐야겠어요.', NULL, NULL);

-- ===================== 2. 댓글 배정 =====================

-- 게시글마다 0~8건을 배정한다. 최근 글일수록 댓글이 쌓일 시간이 짧으므로 10분당 1건으로 제한한다.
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
           created_at AS post_created_at,
           content AS seed,
           TIMESTAMPDIFF(SECOND, created_at, @mock_now) AS post_age,
           POW(CONV(LEFT(SHA2(CONCAT('comment-count-', content), 256), 8), 16, 10) / 4294967296, 1.5) AS popularity
    FROM mock_post
),
commenter AS (
    SELECT cp.*,
           m.member_id AS commenter_id,
           m.nickname AS commenter_nickname,
           ROW_NUMBER() OVER (
               PARTITION BY cp.post_id
               ORDER BY SHA2(CONCAT('commenter-', cp.seed, m.email), 256)
           ) AS comment_no
    FROM commented_post cp
    JOIN member m ON m.member_id <> cp.author_id
    WHERE m.email LIKE 'mock%@mock.momentseoul.test'
),
root_comment AS (
    SELECT c.post_id,
           c.author_id,
           c.commenter_id,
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
       commenter_id,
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
INSERT INTO comment (post_id, member_id, parent_comment_id, content, status, created_at, updated_at)
SELECT post_id, commenter_id, NULL, content, 'ACTIVE', created_at, created_at
FROM mock_comment_plan
ORDER BY created_at, post_id, commenter_id;

-- 게시글 작성자의 대댓글
INSERT INTO comment (post_id, member_id, parent_comment_id, content, status, created_at, updated_at)
SELECT cp.post_id, cp.author_id, c.comment_id, cp.author_reply, 'ACTIVE',
       cp.reply_created_at, cp.reply_created_at
FROM mock_comment_plan cp
JOIN comment c ON c.post_id = cp.post_id
    AND c.member_id = cp.commenter_id
    AND c.parent_comment_id IS NULL
WHERE cp.author_reply IS NOT NULL
ORDER BY cp.reply_created_at, c.comment_id;

-- 원 댓글 작성자의 답글: 대댓글에 단 답글도 parent_comment_id는 원 댓글로 저장한다. (depth 1)
INSERT INTO comment (post_id, member_id, parent_comment_id, content, status, created_at, updated_at)
SELECT cp.post_id, cp.commenter_id, c.comment_id, CONCAT('@', author.nickname, ' ', cp.thanks_reply), 'ACTIVE',
       cp.thanks_created_at, cp.thanks_created_at
FROM mock_comment_plan cp
JOIN comment c ON c.post_id = cp.post_id
    AND c.member_id = cp.commenter_id
    AND c.parent_comment_id IS NULL
JOIN member author ON author.member_id = cp.author_id
WHERE cp.thanks_reply IS NOT NULL
ORDER BY cp.thanks_created_at, c.comment_id;
