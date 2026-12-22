-- Mock 게시글 본문 템플릿: 본문 = 페르소나별 문장 + 페르소나별 마무리
-- 01-member.sql과 같은 세션에서 실행한다.

-- {place}: 장소명, {highlight}: 대표 메뉴·볼거리, {tag}: 띄어쓰기와 기호를 뺀 장소명 (해시태그용)
-- 받침에 따라 조사가 달라지지 않도록 {place}·{highlight} 뒤에는 '에서, 에, 도, 쪽, 근처, 부터' 등만 붙인다.
-- 방문객도 사용하는 문장이므로 거주 사실을 단정하는 표현은 등록 동네에서만 쓰는 LOCAL에만 둔다.
-- 실제 장소에 붙는 문장이므로 부정적인 평가나 가격·할인·대기 시간·출입 규정은 단정하지 않는다.

DROP TEMPORARY TABLE IF EXISTS mock_template, mock_ending;

-- ===================== 1. 문장 (페르소나·카테고리별 4개) =====================

CREATE TEMPORARY TABLE mock_template (
    persona     VARCHAR(10)  NOT NULL,
    category    VARCHAR(10)  NOT NULL,
    template_no INT          NOT NULL,
    content     VARCHAR(300) NOT NULL,
    PRIMARY KEY (persona, category, template_no)
);

-- STUDENT: 프로 자취러 대학원생·사회초년생 (친근한 구어체, 빠른 정보 공유, 소소한 하소연)
INSERT INTO mock_template (persona, category, template_no, content)
VALUES ('STUDENT', 'CAFE', 0, '집에 있으면 눕기만 해서 {place} 나왔어요 ㅋㅋ {highlight} 하나 시켜 놓고 밀린 과제 하는 중.'),
       ('STUDENT', 'CAFE', 1, '{highlight} 땡겨서 {place} 다녀왔어요. 자취방에만 있다가 나오니까 살 것 같음 ㅠㅠ'),
       ('STUDENT', 'CAFE', 2, '친구가 하도 얘기해서 {place} 가 봤는데 {highlight} 제 취향이었어요. 혼자 가도 안 어색해요!'),
       ('STUDENT', 'CAFE', 3, '논문 읽다가 머리 터질 것 같아서 {place} 쪽으로 도망 옴... {highlight} 먹고 다시 힘내 봅니다.'),
       ('STUDENT', 'FOOD', 0, '오늘 한 끼는 {place}에서 {highlight} 먹었어요. 혼밥이었는데 눈치 안 보고 잘 먹고 나왔네요 ㅋㅋ'),
       ('STUDENT', 'FOOD', 1, '과제하다가 {highlight} 생각나서 {place} 다녀옴. 배달비 낼 바엔 걸어가서 먹는 게 낫더라고요 ㅋㅋ'),
       ('STUDENT', 'FOOD', 2, '월급날 기념으로 {place} 갔다 왔어요. {highlight} 먹고 나니까 이번 주 버틸 힘이 생김!'),
       ('STUDENT', 'FOOD', 3, '친구랑 {place}에서 {highlight} 먹었어요. 근처에 혼술하기 좋은 곳도 아시면 알려 주세요!'),
       ('STUDENT', 'WALK', 0, '방구석에만 있기 답답해서 {place} 걷고 왔어요. {highlight} 좋네요. 돈 안 드는 취미 최고 ㅋㅋ'),
       ('STUDENT', 'WALK', 1, '교수님 메일 받고 심란해서 {place} 한 바퀴 돌았어요... {highlight} 보니까 좀 진정됨.'),
       ('STUDENT', 'WALK', 2, '말로만 듣던 {place} 이제야 가 봤어요. {highlight} 좋아서 다음엔 친구 끌고 가려고요 ㅋㅋ'),
       ('STUDENT', 'WALK', 3, '이어폰 꽂고 {place} 걷는 중! {highlight} 보면서 멍때리기 딱 좋아요.'),
       ('STUDENT', 'CULTURE', 0, '주말에 할 거 없어서 {place} 갔는데 {highlight} 보다가 시간 순삭 ㅋㅋ'),
       ('STUDENT', 'CULTURE', 1, '{place} 다녀왔어요! {highlight} 보러 혼자 갔는데 혼자가 더 집중 잘되는 듯.'),
       ('STUDENT', 'CULTURE', 2, '동기들이랑 {place}에서 {highlight} 보고 왔어요. 학생 할인 되는지는 가기 전에 홈페이지 확인해 보세요!'),
       ('STUDENT', 'CULTURE', 3, '맨날 학교랑 집만 오가다가 {place} 와서 {highlight} 보니까 문화인 된 기분 ㅋㅋㅋ'),
       ('STUDENT', 'SHOPPING', 0, '자취방에 둘 거 찾다가 {place} 들렀어요. {highlight} 구경하다 보니 한 시간 지나 있음 ㅋㅋ'),
       ('STUDENT', 'SHOPPING', 1, '첫 출근 준비하려고 {place} 다녀왔어요. {highlight} 보러 갔는데 고르는 게 제일 어렵네요 ㅠㅠ'),
       ('STUDENT', 'SHOPPING', 2, '통장 잔고 생각하면서 {place} 아이쇼핑만 했어요... {highlight} 구경만 해도 재밌긴 해요 ㅋㅋ'),
       ('STUDENT', 'SHOPPING', 3, '친구 생일 선물 찾으러 {place} 왔어요. {highlight} 보는 중인데 추천해 주실 거 있나요?'),
       ('STUDENT', 'MARKET', 0, '자취생 장보기는 역시 시장이죠 ㅋㅋ {place}에서 {highlight} 사 들고 왔어요.'),
       ('STUDENT', 'MARKET', 1, '집 가는 길에 {place} 들러서 {highlight} 사 왔어요. 오늘 저녁 해결!'),
       ('STUDENT', 'MARKET', 2, '{place} 처음 가 봤는데 구경할 거 많아서 신남 ㅋㅋ 일단 {highlight}부터 샀어요.'),
       ('STUDENT', 'MARKET', 3, '본가 반찬 떨어져서 {place} 다녀왔어요. {highlight} 사고 나니까 냉장고가 든든하네요.'),
       ('STUDENT', 'LIFE', 0, '오늘 막차 놓칠 것 같은데 {place}에서 같은 방향으로 택시 같이 타실 분 구해요!'),
       ('STUDENT', 'LIFE', 1, '{place} 근처 자취하시는 분 중에 배달비 N빵 하실 분 계신가요? 혼자 시키면 배달비가 너무 아까워요 ㅠㅠ'),
       ('STUDENT', 'LIFE', 2, '{place} 근처에 밤늦게까지 여는 약국 아시는 분? 어제 급하게 찾다가 한참 헤맸어요 ㅠㅠ'),
       ('STUDENT', 'LIFE', 3, '{place} 근처 친구 원룸 방 배치 바꿔 줬는데 훨씬 넓어 보여요 ㅋㅋ 원룸 인테리어 팁 공유해요!');

-- LOCAL: 동네 터줏대감 토박이·소상공인 (푸근한 말투, 동네 애정, 오지랖 넓은 정보)
INSERT INTO mock_template (persona, category, template_no, content)
VALUES ('LOCAL', 'CAFE', 0, '가게 문 열기 전에 {place} 들러서 {highlight} 한 번 즐기고 왔습니다~ 이런 게 사는 낙이지요.'),
       ('LOCAL', 'CAFE', 1, '우리 동네 오시는 분들, {place}도 한번 들러 보세요~ 저는 {highlight} 좋아합니다.'),
       ('LOCAL', 'CAFE', 2, '동네 친구들이랑 {place}에서 {highlight} 먹으면서 수다 떨다 왔네요. 시간 가는 줄 몰랐어요~'),
       ('LOCAL', 'CAFE', 3, '젊은 사람들만 가는 덴 줄 알았는데 {place} 가 보니 편하고 좋더라고요. {highlight} 맛있게 먹었습니다~'),
       ('LOCAL', 'FOOD', 0, '{highlight} 하면 저는 {place}부터 생각나요~ 동네 놀러 오시는 분들께 늘 권하는 곳입니다.'),
       ('LOCAL', 'FOOD', 1, '날도 쌀쌀한데 {place}에서 {highlight} 한 끼 든든하게 드시고 가세요~ 속이 풀립니다.'),
       ('LOCAL', 'FOOD', 2, '오늘 상인회 분들이랑 {place}에서 {highlight} 먹었습니다. 이웃끼리 먹으니 더 맛있네요~'),
       ('LOCAL', 'FOOD', 3, '동네 토박이가 한 말씀 드리면, {place} 갔을 때는 {highlight} 한번 드셔 보셔야 합니다 ㅎㅎ'),
       ('LOCAL', 'WALK', 0, '아침마다 {place} 도는 게 건강 비결입니다~ {highlight} 좋으니 다들 한번 걸어 보세요.'),
       ('LOCAL', 'WALK', 1, '이 동네 오래 살았어도 {place}만큼 정든 곳이 없네요. {highlight} 보면 마음이 편안해집니다~'),
       ('LOCAL', 'WALK', 2, '가게 쉬는 날이라 집사람이랑 {place} 다녀왔습니다. {highlight} 참 좋더라고요~'),
       ('LOCAL', 'WALK', 3, '{place} 가시는 분들 길 미끄러울 수 있으니 편한 신발 신고 가세요~ 그래도 {highlight} 보면 갈 만합니다.'),
       ('LOCAL', 'CULTURE', 0, '우리 동네에 {place} 있는 거 아시지요? {highlight} 보러 한 번쯤 꼭 들러 보세요~'),
       ('LOCAL', 'CULTURE', 1, '멀리서 친척이 와서 {place} 구경시켜 줬습니다. {highlight} 보더니 아주 좋아하네요~'),
       ('LOCAL', 'CULTURE', 2, '동네 살면서도 자주 못 갔는데 오랜만에 {place} 다녀왔습니다. {highlight} 다시 봐도 좋네요~'),
       ('LOCAL', 'CULTURE', 3, '{place} 가실 분들은 쉬는 날이 있을 수 있으니 미리 확인하고 가세요~ {highlight} 볼만합니다.'),
       ('LOCAL', 'SHOPPING', 0, '조카 선물 사러 {place} 다녀왔습니다. {highlight} 구경하니 세상 참 좋아졌다 싶네요~'),
       ('LOCAL', 'SHOPPING', 1, '{place} 나간 김에 {highlight} 구경 실컷 하고 왔습니다~ 동네에 이런 곳이 있어 편해요.'),
       ('LOCAL', 'SHOPPING', 2, '주말에는 {place} 쪽 길이 붐비니 되도록 지하철 타고 오세요~ {highlight} 천천히 보시고요.'),
       ('LOCAL', 'SHOPPING', 3, '집사람 따라 {place} 갔다가 {highlight} 구경하고, 돌아오는 길에 동네 시장까지 들렀습니다 ㅎㅎ'),
       ('LOCAL', 'MARKET', 0, '오늘도 {place} 한 바퀴 돌고 {highlight} 사 들고 왔습니다~ 상인분들 인심은 여전하네요.'),
       ('LOCAL', 'MARKET', 1, '저녁거리 고민이면 {place} 한번 나와 보세요~ 저는 {highlight} 사 왔습니다.'),
       ('LOCAL', 'MARKET', 2, '{place} 오시면 {highlight}만 사지 마시고 안쪽 골목까지 천천히 둘러보세요. 재미가 쏠쏠합니다~'),
       ('LOCAL', 'MARKET', 3, '마트도 편하지만 저는 {place}만 한 데가 없다고 봅니다. {highlight} 고르면서 안부도 묻고요~'),
       ('LOCAL', 'LIFE', 0, '{place} 근처 도로 공사로 버스가 돌아갈 수 있다고 하네요. 나가시기 전에 버스 앱 한번 확인하세요~'),
       ('LOCAL', 'LIFE', 1, '{place} 근처로 새로 이사 오신 분들, 분리수거 요일이 골목마다 다르니 주민센터에 꼭 확인해 보세요~'),
       ('LOCAL', 'LIFE', 2, '{place} 근처에서 작은 가게 하고 있습니다. 마감 때 남은 반찬은 싸게 드리니 이웃분들 편하게 들르세요~'),
       ('LOCAL', 'LIFE', 3, '{place} 근처 이불 빨래 맡길 세탁소 찾으시는 분 계시면 댓글 주세요. 제가 아는 데 알려 드릴게요~');

-- FAMILY: 주말 나들이·육아맘/대디 (다정하고 예의 바른 존댓말, 실용적인 후기)
INSERT INTO mock_template (persona, category, template_no, content)
VALUES ('FAMILY', 'CAFE', 0, '아이 등원시키고 {place}에서 {highlight} 먹으며 잠깐 쉬었어요. 이런 시간이 참 소중하네요.'),
       ('FAMILY', 'CAFE', 1, '아이와 함께 {place}에 다녀왔습니다. 저는 {highlight} 즐기고, 아이도 옆에서 잘 놀아 주었어요.'),
       ('FAMILY', 'CAFE', 2, '주말 나들이 길에 {place}에 들렀어요. {highlight} 드시고 싶으시면 붐비는 시간은 피해서 가시는 걸 추천드려요.'),
       ('FAMILY', 'CAFE', 3, '주말 아침에 {place}에서 {highlight} 포장해 왔어요. 아이 깨기 전에 집에서 먹으니 여유롭고 좋네요.'),
       ('FAMILY', 'FOOD', 0, '가족 외식으로 {place}에 다녀왔습니다. {highlight} 다 같이 맛있게 먹었어요.'),
       ('FAMILY', 'FOOD', 1, '부모님 모시고 {place}에서 {highlight} 먹었어요. 어른들도 아이도 만족한 한 끼였습니다.'),
       ('FAMILY', 'FOOD', 2, '아이와 {place} 가실 분들은 식사 시간보다 조금 일찍 움직이시면 편해요. 저희는 {highlight} 먹고 왔습니다.'),
       ('FAMILY', 'FOOD', 3, '오늘은 밥하기 힘들어서 {place}에 갔어요. {highlight} 먹고 나니 육아 피로가 조금 풀리네요.'),
       ('FAMILY', 'WALK', 0, '아이와 {place} 나들이 다녀왔어요. {highlight} 좋아서 가족사진도 여러 장 남겼습니다.'),
       ('FAMILY', 'WALK', 1, '주말에 {place} 가실 분들께 공유드려요. {highlight} 좋고요, 차는 되도록 두고 오시는 걸 추천드립니다.'),
       ('FAMILY', 'WALK', 2, '아이가 뛰어놀 곳을 찾다가 {place}에 다녀왔어요. {highlight} 보면서 천천히 걷기 좋았습니다.'),
       ('FAMILY', 'WALK', 3, '{place} 다녀왔습니다. 바람이 차니 아이 겉옷과 따뜻한 물은 꼭 챙기세요. {highlight} 정말 좋네요.'),
       ('FAMILY', 'CULTURE', 0, '아이와 {place}에 다녀왔어요. {highlight} 보면서 이것저것 물어보는데 정말 뿌듯했습니다.'),
       ('FAMILY', 'CULTURE', 1, '주말에 아이와 가 볼 만한 곳 찾으시면 {place} 추천드려요. {highlight} 저희 아이는 재미있어했어요.'),
       ('FAMILY', 'CULTURE', 2, '{place}에서 {highlight} 보고 왔습니다. 관람 시간과 예약 여부는 홈페이지에서 미리 확인하고 가시면 좋아요.'),
       ('FAMILY', 'CULTURE', 3, '날이 추워서 실내외로 둘러볼 곳을 찾다가 {place}에 갔어요. {highlight} 어른이 봐도 좋더라고요.'),
       ('FAMILY', 'SHOPPING', 0, '아이 선물 고르러 {place}에 다녀왔습니다. {highlight} 구경하느라 온 가족이 즐거웠어요.'),
       ('FAMILY', 'SHOPPING', 1, '주말에 아이와 {place} 한 바퀴 돌았어요. {highlight} 둘러보고 간식까지 먹으니 반나절이 금방이네요.'),
       ('FAMILY', 'SHOPPING', 2, '유모차 끌고 {place}에 다녀왔어요. 주말 오후는 붐비니 {highlight} 보실 분들은 오전에 가시는 걸 추천드려요.'),
       ('FAMILY', 'SHOPPING', 3, '아이가 금방 커서 {place}에 또 다녀왔네요. {highlight} 보면서 필요한 것만 골라 왔습니다.'),
       ('FAMILY', 'MARKET', 0, '아이 손 잡고 {place}에서 장 보고 왔어요. {highlight} 사 들고 오는 길이 참 즐거웠습니다.'),
       ('FAMILY', 'MARKET', 1, '{place}에서 {highlight} 사 왔어요. 아이에게 시장 구경시켜 주기에도 좋네요.'),
       ('FAMILY', 'MARKET', 2, '주말 장보기로 {place}에 다녀왔습니다. {highlight} 저녁상에 올리니 가족들이 잘 먹었어요.'),
       ('FAMILY', 'MARKET', 3, '{place} 가실 때 장바구니 꼭 챙기세요. 저는 {highlight} 사고 나니 양손이 가득이었어요.'),
       ('FAMILY', 'LIFE', 0, '{place} 근처 소아과 오픈런 해 보신 분 계실까요? 몇 시쯤 가면 좋을지 경험 나눠 주시면 감사하겠습니다.'),
       ('FAMILY', 'LIFE', 1, '깨끗하게 쓴 아기 의자와 장난감 나눔합니다. {place} 근처에서 전달 가능하니 필요하신 분은 댓글 부탁드려요.'),
       ('FAMILY', 'LIFE', 2, '{place} 근처에 아이와 갈 만한 키즈카페가 있을까요? 다섯 살 아이라 너무 붐비지 않는 곳이면 좋겠습니다.'),
       ('FAMILY', 'LIFE', 3, '유모차로 {place} 이용하시는 분들, 엘리베이터 위치를 미리 확인하고 가시면 훨씬 편해요.');

-- WORKER: 트렌드 민감한 직장인·프로 워커홀릭 (깔끔하고 핵심만)
INSERT INTO mock_template (persona, category, template_no, content)
VALUES ('WORKER', 'CAFE', 0, '{place}, 외근 중 잠깐 들렀습니다. {highlight} 만족. 재방문 예정입니다.'),
       ('WORKER', 'CAFE', 1, '오전 미팅 전 {place}. {highlight}, 그리고 짧은 여유. 하루 시작이 달라지네요.'),
       ('WORKER', 'CAFE', 2, '{place} 다녀왔습니다. 핵심은 {highlight}. 점심시간은 살짝 피해서 가시는 걸 추천합니다.'),
       ('WORKER', 'CAFE', 3, '노트북 들고 {place}. {highlight} 곁들이며 주간 보고 마무리했습니다.'),
       ('WORKER', 'FOOD', 0, '점심 {place}. 메뉴는 {highlight}. 피크 타임만 피하면 여유롭게 먹기 좋습니다.'),
       ('WORKER', 'FOOD', 1, '팀 회식으로 {place} 다녀왔습니다. {highlight} 반응 좋았어요. 다음 회식 후보로 저장.'),
       ('WORKER', 'FOOD', 2, '야근 전 {place}에서 {highlight}. 든든하게 먹고 다시 복귀합니다.'),
       ('WORKER', 'FOOD', 3, '{highlight} 먹고 싶을 때 가는 곳, {place}. 점심 약속 장소로도 무난합니다.'),
       ('WORKER', 'WALK', 0, '퇴근 후 {place} 러닝 완료. {highlight} 좋아서 기록보다 풍경을 챙긴 날.'),
       ('WORKER', 'WALK', 1, '점심시간 20분, {place} 산책. {highlight} 하나로 오후 집중력이 달라집니다.'),
       ('WORKER', 'WALK', 2, '재택근무 끝나고 {place} 한 바퀴. {highlight} 추천합니다.'),
       ('WORKER', 'WALK', 3, '머리 비우러 {place}. {highlight}, 그리고 알림 끈 휴대폰. 충분했습니다.'),
       ('WORKER', 'CULTURE', 0, '반차 내고 {place}. {highlight} 보기에는 역시 평일이 낫습니다.'),
       ('WORKER', 'CULTURE', 1, '{place} 후기. {highlight} 중심으로 천천히 둘러봤고, 한 번 더 갈 생각입니다.'),
       ('WORKER', 'CULTURE', 2, '주말 일정 하나만 고른다면 {place}. {highlight} 놓치지 마세요.'),
       ('WORKER', 'CULTURE', 3, '퇴근길에 {place} 들렀습니다. {highlight} 보며 모드 전환. 운영 시간은 미리 확인하세요.'),
       ('WORKER', 'SHOPPING', 0, '{place} 다녀왔습니다. {highlight} 위주로 빠르게 둘러보기 좋네요.'),
       ('WORKER', 'SHOPPING', 1, '요즘 트렌드 궁금하면 {place}. {highlight} 구경만으로도 감이 옵니다.'),
       ('WORKER', 'SHOPPING', 2, '점심시간에 {place} 다녀왔습니다. {highlight} 보실 분은 주말보다 평일을 추천합니다.'),
       ('WORKER', 'SHOPPING', 3, '선물 살 일 있어서 {place}. {highlight} 쪽 보고 10분 만에 결정했습니다.'),
       ('WORKER', 'MARKET', 0, '퇴근길 {place}. {highlight} 사서 귀가합니다. 오늘 저녁은 이걸로 끝.'),
       ('WORKER', 'MARKET', 1, '외근 나온 김에 {place} 들렀습니다. {highlight} 추천합니다.'),
       ('WORKER', 'MARKET', 2, '대형 마트 대신 {place}. {highlight} 하나만 사도 만족도가 높네요.'),
       ('WORKER', 'MARKET', 3, '주말 오전 {place}. 붐비기 전에 {highlight} 사고 빠졌습니다.'),
       ('WORKER', 'LIFE', 0, '오늘 {place} 출근길 매우 혼잡. 여유 있게 나오시는 걸 추천합니다.'),
       ('WORKER', 'LIFE', 1, '{place} 근처 퇴근 후 러닝 크루 모집합니다. 주 1회, 5km, 초보 환영.'),
       ('WORKER', 'LIFE', 2, '{place} 근처 조용히 카공할 곳 추천 부탁드립니다. 콘센트 있으면 더 좋습니다.'),
       ('WORKER', 'LIFE', 3, '{place} 근처에서 혼자 빠르게 점심 해결할 곳 공유 부탁드립니다. 메뉴는 상관없습니다.');

-- PET: 취미 부자·펫팸족 (밝고 에너지 넘치는 톤, 해시태그 적극 활용)
INSERT INTO mock_template (persona, category, template_no, content)
VALUES ('PET', 'CAFE', 0, '강아지 산책 마치고 {place}에서 {highlight} 포장해 왔어요! 산책 뒤에 먹으니 꿀맛 🐶'),
       ('PET', 'CAFE', 1, '드디어 {place} 다녀왔어요!! {highlight} 기대한 만큼 좋았습니다 ☕'),
       ('PET', 'CAFE', 2, '러닝 모임 끝나고 다 같이 {place} 출동! {highlight} 먹으려고 운동하는 거 맞죠? 😆'),
       ('PET', 'CAFE', 3, '오늘의 카페 투어는 {place}! {highlight} 인증합니다. 반려견 동반은 매장에 먼저 문의해 보세요 🐾'),
       ('PET', 'FOOD', 0, '배드민턴 치고 바로 {place} 직행! {highlight} 먹으니까 에너지 완충이에요 🏸'),
       ('PET', 'FOOD', 1, '{place}에서 {highlight} 먹고 왔어요! 집에서 기다린 강아지한테는 간식으로 사과했습니다 🐶'),
       ('PET', 'FOOD', 2, '취미 모임 뒤풀이는 {place}! {highlight} 앞에서는 모두가 친구 🙌'),
       ('PET', 'FOOD', 3, '{highlight} 좋아하시는 분들 모여라! 오늘 {place} 다녀왔는데 너무 신나게 먹었어요 😋'),
       ('PET', 'WALK', 0, '강아지랑 {place} 근처 한 바퀴 돌고 왔어요! {highlight} 좋아서 저도 강아지도 신났습니다 🐕'),
       ('PET', 'WALK', 1, '오늘 산책 코스는 {place} 근처! {highlight} 최고예요. 안쪽은 반려견 출입 가능한지 먼저 확인해 주세요 🐾'),
       ('PET', 'WALK', 2, '{place} 러닝 완료!! {highlight} 덕분에 하나도 안 힘들었어요 🏃'),
       ('PET', 'WALK', 3, '{place} 근처에서 산책 친구 만났어요! {highlight} 보면서 강아지들끼리 인사도 했답니다 🐶'),
       ('PET', 'CULTURE', 0, '취미 부자의 주말은 바쁩니다! 오늘은 {place}에서 {highlight} 보고 왔어요 🎨'),
       ('PET', 'CULTURE', 1, '{place} 다녀왔어요! {highlight} 보면서 사진 백 장 찍었습니다 📸'),
       ('PET', 'CULTURE', 2, '{highlight} 좋아하시는 분들 {place} 꼭 가 보세요! 저는 벌써 두 번째예요 😍'),
       ('PET', 'CULTURE', 3, '산책 나왔다가 {place}까지 와 버렸어요! {highlight} 보러 다음엔 친구들이랑 또 올래요 🙌'),
       ('PET', 'SHOPPING', 0, '{place}에서 {highlight} 구경하고 왔어요! 강아지 옷도 있나 두리번거린 건 비밀 🤫'),
       ('PET', 'SHOPPING', 1, '플리마켓 준비하면서 {place} 다녀왔어요! {highlight} 보니까 아이디어가 막 떠오르네요 💡'),
       ('PET', 'SHOPPING', 2, '러닝복 보러 갔다가 {place}에서 {highlight} 구경만 한 시간 했어요 😂'),
       ('PET', 'SHOPPING', 3, '친구랑 {place} 나들이! {highlight} 구경하고 사진도 잔뜩 찍었어요 📸'),
       ('PET', 'MARKET', 0, '{place} 구경 다녀왔어요! {highlight} 사 들고 오는 길, 발걸음이 가볍습니다 🎶'),
       ('PET', 'MARKET', 1, '오늘의 시장 투어는 {place}! {highlight}부터 사고 시작했어요 😋'),
       ('PET', 'MARKET', 2, '산책 코스에 {place} 넣는 분 저 말고 또 있나요? {highlight} 사러 또 갔습니다 🙋'),
       ('PET', 'MARKET', 3, '모임에 가져갈 간식 사러 {place} 다녀왔어요! {highlight} 인기 폭발이었습니다 🎉'),
       ('PET', 'LIFE', 0, '{place} 근처에서 같이 배드민턴 치실 분 구해요! 실력은 상관없고 즐겁게 치실 분이면 환영입니다 🏸'),
       ('PET', 'LIFE', 1, '{place} 근처 길고양이 급식소 같이 챙겨 주실 분 계신가요? 날이 추워서 물그릇이 자꾸 얼어요 🐱'),
       ('PET', 'LIFE', 2, '{place} 근처 이웃들이랑 작은 플리마켓 해 보고 싶어요! 관심 있으신 분 댓글 주세요 🛍️'),
       ('PET', 'LIFE', 3, '{place} 근처 강아지 산책 메이트 구합니다! 저희 강아지는 다섯 살이고 친구를 정말 좋아해요 🐶');

-- ===================== 2. 마무리 (페르소나별 6개) =====================

CREATE TEMPORARY TABLE mock_ending (
    persona   VARCHAR(10)  NOT NULL,
    ending_no INT          NOT NULL,
    content   VARCHAR(100) NOT NULL,
    PRIMARY KEY (persona, ending_no)
);

INSERT INTO mock_ending (persona, ending_no, content)
VALUES ('STUDENT', 0, ''),
       ('STUDENT', 1, '자취생분들 참고하세요 ㅋㅋ'),
       ('STUDENT', 2, '다들 오늘도 화이팅입니다 ㅠㅠ'),
       ('STUDENT', 3, '비슷한 분 있으면 댓글 ㄱㄱ'),
       ('STUDENT', 4, '이상 지나가던 자취러였습니다 ㅋㅋ'),
       ('STUDENT', 5, '내일은 진짜 일찍 자야지...'),
       ('LOCAL', 0, ''),
       ('LOCAL', 1, '참고하세요~'),
       ('LOCAL', 2, '오늘도 좋은 하루 보내세요~'),
       ('LOCAL', 3, '궁금한 거 있으면 편하게 물어보세요 ㅎㅎ'),
       ('LOCAL', 4, '감기 조심들 하시고요~'),
       ('LOCAL', 5, '우리 동네 많이 사랑해 주세요~'),
       ('FAMILY', 0, ''),
       ('FAMILY', 1, '도움이 되셨으면 좋겠습니다.'),
       ('FAMILY', 2, '좋은 정보 있으시면 함께 나눠 주세요.'),
       ('FAMILY', 3, '육아하시는 분들 모두 힘내세요!'),
       ('FAMILY', 4, '다들 따뜻한 하루 보내세요.'),
       ('FAMILY', 5, '비슷한 또래 키우시는 분들 반갑습니다 😊'),
       ('WORKER', 0, ''),
       ('WORKER', 1, '참고하세요.'),
       ('WORKER', 2, '이상입니다.'),
       ('WORKER', 3, '저장해 두시면 유용합니다.'),
       ('WORKER', 4, '다들 칼퇴하세요.'),
       ('WORKER', 5, '의견 있으시면 댓글 주세요.'),
       ('PET', 0, '#{tag} #동네기록'),
       ('PET', 1, '#{tag} #산책스타그램'),
       ('PET', 2, '#{tag} #취미부자 #일상'),
       ('PET', 3, '#{tag} #펫팸족 #댕댕이'),
       ('PET', 4, '#{tag} #오늘도신나게'),
       ('PET', 5, '#{tag} #주말기록 #동네친구');
