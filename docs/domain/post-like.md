# 좋아요(PostLike)

게시글 공감 및 인기 콘텐츠 지표.

## 필드

- post_like_id: 좋아요 Id (PK)
- post_id: 게시글 Id (FK → Post)
- member_id: 회원 Id (FK → Member)
- created_at: 생성 일시

> `(post_id, member_id)` Unique 제약

## 규칙

- 좋아요는 현재 위치 Zone이 게시글의 Zone과 같은 회원만 누를 수 있다.
- 삭제(DELETED)된 게시글에는 좋아요를 누를 수 없다.
- 회원은 동일한 게시글에 좋아요를 1번만 누를 수 있다.
    - DB의 `(post_id, member_id)` Unique 제약으로 동시 요청 시에도 중복 저장을 방지한다.
- 이미 좋아요를 누른 게시글에 다시 요청할 경우 좋아요가 취소되며, 데이터를 삭제한다 (hard delete).
- 게시글 조회 시 좋아요 수와 조회한 회원의 좋아요 여부를 함께 제공한다.
- 회원이 탈퇴하면 해당 회원의 좋아요는 모두 삭제한다.
