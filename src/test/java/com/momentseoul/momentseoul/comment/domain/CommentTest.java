package com.momentseoul.momentseoul.comment.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import java.time.LocalDateTime;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class CommentTest {

    private static final Long POST_ID = 10L;
    private static final Long OTHER_POST_ID = 20L;
    private static final Long WRITER_ID = 1L;
    private static final Long OTHER_MEMBER_ID = 2L;
    private static final Long ROOT_COMMENT_ID = 100L;
    private static final Long REPLY_COMMENT_ID = 101L;

    // ===== 원 댓글 생성 =====

    @Test
    @DisplayName("필수 정보를 모두 입력해 원 댓글을 생성하면 부모 댓글 없이 ACTIVE 상태로 초기화된다.")
    void create_validInput_createsActiveRootComment() {
        // given
        String content = "여기 붕어빵 맛있어요";

        // when
        Comment comment = Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, content);

        // then
        assertThat(comment.getCommentId()).isNull();
        assertThat(comment.getPostId()).isEqualTo(POST_ID);
        assertThat(comment.getMemberId()).isEqualTo(WRITER_ID);
        assertThat(comment.getResidentType()).isEqualTo(ResidentType.RESIDENT);
        assertThat(comment.getParentCommentId()).isNull();
        assertThat(comment.getContent()).isEqualTo(content);
        assertThat(comment.getStatus()).isEqualTo(CommentStatus.ACTIVE);
        assertThat(comment.isReply()).isFalse();
        assertThat(comment.isActive()).isTrue();
        assertThat(comment.isDeleted()).isFalse();
        assertThat(comment.getCreatedAt()).isNotNull();
        assertThat(comment.getUpdatedAt()).isEqualTo(comment.getCreatedAt());
    }

    @Test
    @DisplayName("본문이 1자이면 댓글이 정상 생성된다.")
    void create_contentWithOneCharacter_createsComment() {
        // given
        String content = "a";

        // when
        Comment comment = Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, content);

        // then
        assertThat(comment.getContent()).isEqualTo(content);
    }

    @Test
    @DisplayName("본문이 500자이면 댓글이 정상 생성된다.")
    void create_contentWith500Characters_createsComment() {
        // given
        String content = "가".repeat(500);

        // when
        Comment comment = Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, content);

        // then
        assertThat(comment.getContent()).hasSize(500);
    }

    @Test
    @DisplayName("이모지 500개로 이루어진 본문은 500자로 계산되어 댓글이 정상 생성된다.")
    void create_contentWith500Emojis_countsByCodePoint() {
        // given
        String content = "😀".repeat(500);

        // when
        Comment comment = Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, content);

        // then
        assertThat(comment.getContent().codePointCount(0, comment.getContent().length())).isEqualTo(500);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   ", "\t", "\n"})
    @DisplayName("본문이 null이거나 비어 있거나 공백만으로 이루어져 있으면 INVALID_CONTENT 예외가 발생한다.")
    void create_nullOrBlankContent_throwsInvalidContent(String invalidContent) {
        // given & when & then
        assertThatThrownBy(() -> Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, invalidContent))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("본문이 500자를 초과하면 INVALID_CONTENT 예외가 발생한다.")
    void create_contentOver500Characters_throwsInvalidContent() {
        // given
        String tooLongContent = "가".repeat(501);

        // when & then
        assertThatThrownBy(() -> Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, tooLongContent))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("게시글 ID 없이 댓글을 생성하면 NullPointerException이 발생한다.")
    void create_nullPostId_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> Comment.create(null, WRITER_ID, ResidentType.RESIDENT, "본문"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("작성자 ID 없이 댓글을 생성하면 NullPointerException이 발생한다.")
    void create_nullMemberId_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> Comment.create(POST_ID, null, ResidentType.RESIDENT, "본문"))
                .isInstanceOf(NullPointerException.class);
    }

    @Test
    @DisplayName("주민/방문객 구분 없이 댓글을 생성하면 NullPointerException이 발생한다.")
    void create_nullResidentType_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> Comment.create(POST_ID, WRITER_ID, null, "본문"))
                .isInstanceOf(NullPointerException.class);
    }

    // ===== 대댓글 생성 =====

    @Test
    @DisplayName("주민의 댓글에 방문객이 대댓글을 작성하면 대댓글 작성자 기준인 VISITOR로 저장된다.")
    void createReply_visitorToResidentComment_usesReplyWriterResidentType() {
        // given
        Comment root = createPersistedRootComment(ROOT_COMMENT_ID);

        // when
        Comment reply = Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.VISITOR, "저도 가봤어요", root);

        // then
        assertThat(root.getResidentType()).isEqualTo(ResidentType.RESIDENT);
        assertThat(reply.getResidentType()).isEqualTo(ResidentType.VISITOR);
    }

    @Test
    @DisplayName("원 댓글에 대댓글을 작성하면 부모 댓글 ID가 원 댓글 ID로 저장된다.")
    void createReply_toRootComment_setsParentToRootCommentId() {
        // given
        Comment root = createPersistedRootComment(ROOT_COMMENT_ID);

        // when
        Comment reply = Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, "저도 가봤어요", root);

        // then
        assertThat(reply.getParentCommentId()).isEqualTo(ROOT_COMMENT_ID);
        assertThat(reply.getPostId()).isEqualTo(POST_ID);
        assertThat(reply.getMemberId()).isEqualTo(OTHER_MEMBER_ID);
        assertThat(reply.getContent()).isEqualTo("저도 가봤어요");
        assertThat(reply.getStatus()).isEqualTo(CommentStatus.ACTIVE);
        assertThat(reply.isReply()).isTrue();
    }

    @Test
    @DisplayName("대댓글에 다시 답글을 작성해도 부모 댓글 ID는 원 댓글 ID로 저장된다.")
    void createReply_toReplyComment_setsParentToRootCommentId() {
        // given
        Comment root = createPersistedRootComment(ROOT_COMMENT_ID);
        Comment reply = createPersistedReply(REPLY_COMMENT_ID, root);

        // when
        Comment replyToReply = Comment.createReply(POST_ID, WRITER_ID, ResidentType.RESIDENT, "@닉네임 감사합니다", reply);

        // then
        assertThat(replyToReply.getParentCommentId()).isEqualTo(ROOT_COMMENT_ID);
        assertThat(replyToReply.isReply()).isTrue();
    }

    @Test
    @DisplayName("다른 게시글에 속한 댓글을 부모로 지정하면 INVALID_PARENT_COMMENT 예외가 발생한다.")
    void createReply_parentInOtherPost_throwsInvalidParentComment() {
        // given
        Comment root = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> Comment.createReply(OTHER_POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, "답글", root))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_PARENT_COMMENT);
    }

    @Test
    @DisplayName("삭제된 댓글에 대댓글을 작성하면 NOT_FOUND 예외가 발생한다.")
    void createReply_deletedParent_throwsNotFound() {
        // given
        Comment deletedRoot = createDeletedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, "답글", deletedRoot))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("대댓글 본문이 500자를 초과하면 INVALID_CONTENT 예외가 발생한다.")
    void createReply_contentOver500Characters_throwsInvalidContent() {
        // given
        Comment root = createPersistedRootComment(ROOT_COMMENT_ID);
        String tooLongContent = "가".repeat(501);

        // when & then
        assertThatThrownBy(() -> Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, tooLongContent, root))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("부모 댓글 없이 대댓글을 생성하면 NullPointerException이 발생한다.")
    void createReply_nullParent_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, "답글", null))
                .isInstanceOf(NullPointerException.class);
    }

    // ===== 작성자 판정 =====

    @Test
    @DisplayName("댓글 작성자 ID로 확인하면 작성자 본인으로 판정한다.")
    void isWrittenBy_writerId_returnsTrue() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThat(comment.isWrittenBy(WRITER_ID)).isTrue();
    }

    @Test
    @DisplayName("다른 회원 ID로 확인하면 작성자 본인이 아니라고 판정한다.")
    void isWrittenBy_otherMemberId_returnsFalse() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThat(comment.isWrittenBy(OTHER_MEMBER_ID)).isFalse();
    }

    // ===== 수정 =====

    @Test
    @DisplayName("댓글을 수정해도 작성 시점의 주민/방문객 구분은 유지된다.")
    void update_owner_keepsResidentType() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when
        comment.update(WRITER_ID, "수정된 댓글");

        // then
        assertThat(comment.getResidentType()).isEqualTo(ResidentType.RESIDENT);
    }

    @Test
    @DisplayName("작성자가 규칙에 맞는 본문으로 수정하면 본문과 수정 일시가 갱신된다.")
    void update_owner_updatesContentAndUpdatedAt() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);
        LocalDateTime pastTime = LocalDateTime.of(2026, 1, 1, 0, 0);
        ReflectionTestUtils.setField(comment, "updatedAt", pastTime);

        // when
        comment.update(WRITER_ID, "수정된 댓글");

        // then
        assertThat(comment.getContent()).isEqualTo("수정된 댓글");
        assertThat(comment.getUpdatedAt()).isAfter(pastTime);
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 수정하면 NOT_COMMENT_OWNER 예외가 발생한다.")
    void update_notOwner_throwsNotCommentOwner() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> comment.update(OTHER_MEMBER_ID, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_COMMENT_OWNER);
    }

    @Test
    @DisplayName("삭제된 댓글을 수정하면 NOT_FOUND 예외가 발생한다.")
    void update_deletedComment_throwsNotFound() {
        // given
        Comment comment = createDeletedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> comment.update(WRITER_ID, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("500자를 초과하는 본문으로 수정하면 INVALID_CONTENT 예외가 발생한다.")
    void update_contentOver500Characters_throwsInvalidContent() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);
        String tooLongContent = "가".repeat(501);

        // when & then
        assertThatThrownBy(() -> comment.update(WRITER_ID, tooLongContent))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("공백만으로 이루어진 본문으로 수정하면 INVALID_CONTENT 예외가 발생한다.")
    void update_blankContent_throwsInvalidContent() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> comment.update(WRITER_ID, "   "))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    // ===== 삭제 =====

    @Test
    @DisplayName("작성자가 댓글을 삭제하면 상태가 DELETED로 변경된다.")
    void delete_owner_changesStatusToDeleted() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when
        comment.delete(WRITER_ID);

        // then
        assertThat(comment.getStatus()).isEqualTo(CommentStatus.DELETED);
        assertThat(comment.isDeleted()).isTrue();
        assertThat(comment.isActive()).isFalse();
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 삭제하면 NOT_COMMENT_OWNER 예외가 발생한다.")
    void delete_notOwner_throwsNotCommentOwner() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> comment.delete(OTHER_MEMBER_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_COMMENT_OWNER);
    }

    @Test
    @DisplayName("이미 삭제된 댓글을 다시 삭제하면 NOT_FOUND 예외가 발생한다.")
    void delete_deletedComment_throwsNotFound() {
        // given
        Comment comment = createDeletedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(() -> comment.delete(WRITER_ID))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    // ===== 활성 상태 검증 =====

    @Test
    @DisplayName("ACTIVE 상태인 댓글은 활성 상태 검증을 통과한다.")
    void validateActive_activeComment_passes() {
        // given
        Comment comment = createPersistedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatCode(comment::validateActive).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("삭제된 댓글의 활성 상태를 검증하면 NOT_FOUND 예외가 발생한다.")
    void validateActive_deletedComment_throwsNotFound() {
        // given
        Comment comment = createDeletedRootComment(ROOT_COMMENT_ID);

        // when & then
        assertThatThrownBy(comment::validateActive)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    private Comment createPersistedRootComment(Long commentId) {
        Comment comment = Comment.create(POST_ID, WRITER_ID, ResidentType.RESIDENT, "원래 댓글");
        ReflectionTestUtils.setField(comment, "commentId", commentId);
        return comment;
    }

    private Comment createPersistedReply(Long commentId, Comment parent) {
        Comment reply = Comment.createReply(POST_ID, OTHER_MEMBER_ID, ResidentType.RESIDENT, "원래 대댓글", parent);
        ReflectionTestUtils.setField(reply, "commentId", commentId);
        return reply;
    }

    private Comment createDeletedRootComment(Long commentId) {
        Comment comment = createPersistedRootComment(commentId);
        comment.delete(WRITER_ID);
        return comment;
    }
}
