# 댓글(Comment)

게시글 내 의견 및 로컬 팁 공유. AI 분석 데이터로 활용한다.

## 필드

- comment_id: 댓글 Id (PK)
- post_id: 게시글 Id (FK → Post)
- member_id: 작성자 Id (FK → Member)
- resident_type: 작성 시점 주민/방문객 구분 (RESIDENT, VISITOR)
- parent_comment_id: 부모 댓글 Id (FK → Comment, Nullable) (원 댓글인 경우 NULL, 대댓글인 경우 원 댓글 Id)
- content: 내용
- status: 상태 (ACTIVE, DELETED)
- created_at: 작성 일시
- updated_at: 수정 일시

## 규칙

### 작성

- 댓글은 현재 위치 Zone이 게시글의 Zone과 같은 회원만 작성할 수 있다.
- 삭제(DELETED)된 게시글에는 댓글을 작성할 수 없다.
- 댓글은 본문(content)을 1자 이상 500자 이하로 필수로 입력해야 한다.
- 댓글과 대댓글 작성 시 작성 시점의 작성자 주민/방문객 구분(resident_type)이 자동으로 함께 저장된다.

### 대댓글

- 대댓글 작성 시 parent_comment_id에 원 댓글 Id를 지정한다.
- 부모 댓글과 대댓글은 반드시 동일한 게시글에 속해야 한다.
- 대댓글은 depth 1까지만 허용한다.
    - 대댓글에 답글을 작성하더라도 parent_comment_id는 **원 댓글 Id**로 저장하여, 모든 대댓글이 원 댓글의 하위 depth로 동일하게 유지되도록 한다.
    - 누구에게 단 답글인지는 프론트엔드에서 본문 앞에 `@닉네임`을 붙여 표시한다 (별도 필드 없음).

### 조회

- 댓글은 게시글 조회 규칙을 따른다 (현재 위치 Zone이 게시글의 Zone과 같을 때만 열람 가능).
- 삭제(DELETED)된 댓글은 조회되지 않는다.
- 작성 시점에 저장된 `resident_type`을 원 댓글과 대댓글에 함께 제공하여 주민/방문객 뱃지로 표시한다.
    - 작성자가 이후 등록 동네를 변경하거나 탈퇴하더라도 기존 댓글의 `resident_type`은 작성 당시 값으로 유지된다.
- 탈퇴한 회원의 댓글은 유지되며, 작성자는 "탈퇴한 회원"으로 표시한다.

### 수정

- 댓글은 작성자 본인만 수정할 수 있다.
- 현재 위치 Zone이 게시글의 Zone과 같을 때만 수정할 수 있다.
- 작성 시와 동일한 규칙(1자 이상 500자 이하)을 적용하며, 수정 시 updated_at을 갱신한다.
- `resident_type`은 수정할 수 없다.

### 삭제

- 댓글은 작성자 본인만 삭제할 수 있으며, 삭제 시 status를 DELETED로 바꾼다 (soft delete).
- 원 댓글을 삭제하면 해당 댓글의 대댓글도 모두 status를 DELETED로 바꾼다.
- 대댓글을 삭제하면 해당 대댓글만 삭제된다.
- 게시글이 삭제되면 해당 게시글의 모든 댓글 status를 DELETED로 바꾼다.
