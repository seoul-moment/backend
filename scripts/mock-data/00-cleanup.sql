-- 이전에 적재한 Mock 데이터 삭제
-- Mock 회원은 이메일 도메인(@mock.momentseoul.test)으로 구분한다.
-- 시연 중 Mock 게시글에 달린 일반 회원의 댓글·좋아요도 외래 키 때문에 함께 삭제된다.

DELETE pl
FROM post_like pl
JOIN post p ON p.post_id = pl.post_id
JOIN member liker ON liker.member_id = pl.member_id
JOIN member author ON author.member_id = p.member_id
WHERE liker.email LIKE '%@mock.momentseoul.test'
   OR author.email LIKE '%@mock.momentseoul.test';

-- 원 댓글을 참조하는 대댓글부터 삭제한다.
DELETE reply
FROM comment reply
JOIN comment parent ON parent.comment_id = reply.parent_comment_id
JOIN post p ON p.post_id = reply.post_id
JOIN member replier ON replier.member_id = reply.member_id
JOIN member parent_author ON parent_author.member_id = parent.member_id
JOIN member post_author ON post_author.member_id = p.member_id
WHERE replier.email LIKE '%@mock.momentseoul.test'
   OR parent_author.email LIKE '%@mock.momentseoul.test'
   OR post_author.email LIKE '%@mock.momentseoul.test';

DELETE c
FROM comment c
JOIN post p ON p.post_id = c.post_id
JOIN member commenter ON commenter.member_id = c.member_id
JOIN member post_author ON post_author.member_id = p.member_id
WHERE commenter.email LIKE '%@mock.momentseoul.test'
   OR post_author.email LIKE '%@mock.momentseoul.test';

DELETE pi
FROM post_image pi
JOIN post p ON p.post_id = pi.post_id
JOIN member author ON author.member_id = p.member_id
WHERE author.email LIKE '%@mock.momentseoul.test';

DELETE p
FROM post p
JOIN member author ON author.member_id = p.member_id
WHERE author.email LIKE '%@mock.momentseoul.test';

DELETE FROM member
WHERE email LIKE '%@mock.momentseoul.test';
