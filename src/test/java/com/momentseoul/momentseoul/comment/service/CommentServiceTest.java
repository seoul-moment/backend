package com.momentseoul.momentseoul.comment.service;

import com.momentseoul.momentseoul.comment.controller.dto.response.CommentListResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentReplyResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentResponse;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ServiceTest
@RequiredArgsConstructor
class CommentServiceTest {

    // FixedClockTestConfiguration 기준 현재 시각: 2026-12-12 09:00 (KST)
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);

    private final CommentService commentService;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long otherZoneId;
    private Long memberId;
    private Long postId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        otherZoneId = insertZone("마포구");
        memberId = insertMember("member1", "ACTIVE");
        postId = insertPost(memberId, zoneId, "ACTIVE");
    }

    // ===================== getComments: 계층 구조·정렬 =====================

    @Test
    @DisplayName("원 댓글은 작성순으로, 대댓글은 원 댓글 아래에 작성순으로 묶어 조회한다.")
    void getComments_rootsAndReplies_returnsHierarchyInCreatedOrder() {
        // given
        Long firstRootId = insertComment(postId, null, memberId, "ACTIVE", NOW, NOW);
        Long secondRootId = insertComment(postId, null, memberId, "ACTIVE", NOW.plusMinutes(1), NOW.plusMinutes(1));
        Long firstReplyId = insertComment(postId, firstRootId, memberId, "ACTIVE", NOW.plusMinutes(2), NOW.plusMinutes(2));
        Long secondReplyId = insertComment(postId, firstRootId, memberId, "ACTIVE", NOW.plusMinutes(3), NOW.plusMinutes(3));

        // when
        CommentListResponse response = commentService.getComments(memberId, zoneId, postId);

        // then
        assertThat(response.comments()).extracting(CommentResponse::commentId)
                .containsExactly(firstRootId, secondRootId);
        assertThat(response.comments().get(0).replies()).extracting(CommentReplyResponse::commentId)
                .containsExactly(firstReplyId, secondReplyId);
        assertThat(response.comments().get(0).replies()).extracting(CommentReplyResponse::parentCommentId)
                .containsOnly(firstRootId);
        assertThat(response.comments().get(1).replies()).isEmpty();
    }

    @Test
    @DisplayName("댓글이 없는 게시글이면 빈 댓글 목록을 반환한다.")
    void getComments_noComment_returnsEmptyList() {
        // when
        CommentListResponse response = commentService.getComments(memberId, zoneId, postId);

        // then
        assertThat(response.comments()).isEmpty();
    }

    @Test
    @DisplayName("삭제된 원 댓글과 삭제된 대댓글은 목록에서 제외한다.")
    void getComments_deletedComments_excludesDeleted() {
        // given
        Long activeRootId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, null, "DELETED");
        Long activeReplyId = insertComment(postId, activeRootId, "ACTIVE");
        insertComment(postId, activeRootId, "DELETED");

        // when
        CommentListResponse response = commentService.getComments(memberId, zoneId, postId);

        // then
        assertThat(response.comments()).extracting(CommentResponse::commentId).containsExactly(activeRootId);
        assertThat(response.comments().getFirst().replies()).extracting(CommentReplyResponse::commentId)
                .containsExactly(activeReplyId);
    }

    // ===================== getComments: 작성자·mine·edited 표시 =====================

    @Test
    @DisplayName("작성자 닉네임·프로필 이미지와 KST 작성 일시를 함께 반환한다.")
    void getComments_activeAuthor_returnsAuthorInfoAndKstCreatedAt() {
        // given
        insertComment(postId, null, "ACTIVE");

        // when
        CommentResponse comment = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(comment.authorNickname()).isEqualTo("member1");
        assertThat(comment.authorProfileImageUrl()).isEqualTo("/images/default-profile.png");
        assertThat(comment.content()).isEqualTo("댓글 본문");
        assertThat(comment.createdAt()).isEqualTo(OffsetDateTime.of(NOW, ZoneOffset.ofHours(9)));
    }

    @Test
    @DisplayName("탈퇴한 회원의 댓글은 유지되고 작성자 닉네임이 \"탈퇴한 회원\"으로 표시된다.")
    void getComments_withdrawnAuthor_displaysWithdrawnMember() {
        // given
        Long withdrawnMemberId = insertMember("withdrawn_99", "INACTIVE");
        Long rootId = insertComment(postId, null, withdrawnMemberId, "ACTIVE");
        insertComment(postId, rootId, withdrawnMemberId, "ACTIVE");

        // when
        CommentResponse comment = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(comment.authorNickname()).isEqualTo("탈퇴한 회원");
        assertThat(comment.replies().getFirst().authorNickname()).isEqualTo("탈퇴한 회원");
    }

    @Test
    @DisplayName("요청 회원이 작성한 댓글은 mine이 true, 다른 회원이 작성한 댓글은 false로 반환한다.")
    void getComments_requesterAndOtherWriter_returnsMineFlag() {
        // given
        Long otherMemberId = insertMember("member2", "ACTIVE");
        Long myRootId = insertComment(postId, null, memberId, "ACTIVE");
        insertComment(postId, myRootId, otherMemberId, "ACTIVE");

        // when
        CommentResponse comment = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(comment.mine()).isTrue();
        assertThat(comment.replies().getFirst().mine()).isFalse();
    }

    @Test
    @DisplayName("수정 일시가 작성 일시와 다르면 edited가 true, 같으면 false로 반환한다.")
    void getComments_editedAndNotEdited_returnsEditedFlag() {
        // given
        Long editedRootId = insertComment(postId, null, memberId, "ACTIVE", NOW, NOW.plusMinutes(5));
        insertComment(postId, editedRootId, memberId, "ACTIVE", NOW.plusMinutes(1), NOW.plusMinutes(1));

        // when
        CommentResponse comment = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(comment.edited()).isTrue();
        assertThat(comment.replies().getFirst().edited()).isFalse();
    }

    // ===================== getComments: 게시글·Zone 검증 =====================

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 ZONE_MISMATCH 예외가 발생한다.")
    void getComments_otherZone_throwsZoneMismatch() {
        // given
        insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.getComments(memberId, otherZoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("삭제된 게시글의 댓글 목록을 조회하면 게시글 NOT_FOUND 예외가 발생한다.")
    void getComments_deletedPost_throwsPostNotFound() {
        // given
        Long deletedPostId = insertPost(memberId, zoneId, "DELETED");

        // when & then
        assertThatThrownBy(() -> commentService.getComments(memberId, zoneId, deletedPostId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 게시글의 댓글 목록을 조회하면 게시글 NOT_FOUND 예외가 발생한다.")
    void getComments_notExistingPost_throwsPostNotFound() {
        // when & then
        assertThatThrownBy(() -> commentService.getComments(memberId, zoneId, 999L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== createComment: 원 댓글 =====================

    @Test
    @DisplayName("현재 위치 Zone의 게시글에 원 댓글을 작성하면 부모 댓글 없이 ACTIVE 상태로 저장되고 댓글 ID를 반환한다.")
    void createComment_rootComment_savesActiveComment() {
        // given
        String content = "여기 붕어빵 맛있어요";

        // when
        Long commentId = commentService.createComment(memberId, zoneId, postId, null, content);

        // then
        Map<String, Object> row = findComment(commentId);
        assertThat(row.get("post_id")).isEqualTo(postId);
        assertThat(row.get("member_id")).isEqualTo(memberId);
        assertThat(row.get("parent_comment_id")).isNull();
        assertThat(row.get("content")).isEqualTo(content);
        assertThat(row.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("다른 회원의 게시글에도 같은 Zone이면 댓글을 작성할 수 있다.")
    void createComment_otherMembersPost_savesComment() {
        // given
        Long otherMemberId = insertMember("member2", "ACTIVE");

        // when
        Long commentId = commentService.createComment(otherMemberId, zoneId, postId, null, "좋은 정보 감사합니다");

        // then
        assertThat(findComment(commentId).get("member_id")).isEqualTo(otherMemberId);
    }

    // ===================== createComment: 대댓글 =====================

    @Test
    @DisplayName("원 댓글에 대댓글을 작성하면 부모 댓글 ID가 원 댓글 ID로 저장된다.")
    void createComment_replyToRootComment_savesParentCommentId() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");

        // when
        Long replyId = commentService.createComment(memberId, zoneId, postId, rootId, "저도 가봤어요");

        // then
        assertThat(findComment(replyId).get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("대댓글에 답글을 작성하면 부모 댓글 ID가 원 댓글 ID로 저장되어 depth 1이 유지된다.")
    void createComment_replyToReply_savesRootCommentIdAsParent() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");

        // when
        Long nestedReplyId = commentService.createComment(memberId, zoneId, postId, replyId, "@member1 맞아요");

        // then
        assertThat(findComment(nestedReplyId).get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("다른 게시글의 댓글을 부모로 지정하면 INVALID_PARENT_COMMENT 예외가 발생하고 댓글이 저장되지 않는다.")
    void createComment_parentInOtherPost_throwsInvalidParentComment() {
        // given
        Long otherPostId = insertPost(memberId, zoneId, "ACTIVE");
        Long otherPostCommentId = insertComment(otherPostId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, postId, otherPostCommentId, "답글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_PARENT_COMMENT);
        assertThat(countComments(postId)).isZero();
    }

    @Test
    @DisplayName("삭제된 댓글을 부모로 지정하면 댓글 NOT_FOUND 예외가 발생한다.")
    void createComment_deletedParent_throwsCommentNotFound() {
        // given
        Long deletedParentId = insertComment(postId, null, "DELETED");

        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, postId, deletedParentId, "답글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 댓글을 부모로 지정하면 댓글 NOT_FOUND 예외가 발생한다.")
    void createComment_notExistingParent_throwsCommentNotFound() {
        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, postId, 999L, "답글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    // ===================== createComment: 게시글·Zone·회원 검증 =====================

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 ZONE_MISMATCH 예외가 발생한다.")
    void createComment_otherZone_throwsZoneMismatch() {
        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, otherZoneId, postId, null, "댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("삭제된 게시글에 댓글을 작성하면 게시글 NOT_FOUND 예외가 발생한다.")
    void createComment_deletedPost_throwsPostNotFound() {
        // given
        Long deletedPostId = insertPost(memberId, zoneId, "DELETED");

        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, deletedPostId, null, "댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 게시글에 댓글을 작성하면 게시글 NOT_FOUND 예외가 발생한다.")
    void createComment_notExistingPost_throwsPostNotFound() {
        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, 999L, null, "댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 댓글을 작성하면 INACTIVE_MEMBER 예외가 발생한다.")
    void createComment_inactiveMember_throwsInactiveMember() {
        // given
        Long inactiveMemberId = insertMember("inactive", "INACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.createComment(inactiveMemberId, zoneId, postId, null, "댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    // ===================== createComment: 본문 검증 =====================

    @Test
    @DisplayName("본문이 500자를 초과하면 INVALID_CONTENT 예외가 발생하고 댓글이 저장되지 않는다.")
    void createComment_contentOver500_throwsInvalidContent() {
        // given
        String content = "가".repeat(501);

        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, postId, null, content))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
        assertThat(countComments(postId)).isZero();
    }

    @Test
    @DisplayName("본문이 공백만으로 이루어져 있으면 INVALID_CONTENT 예외가 발생한다.")
    void createComment_blankContent_throwsInvalidContent() {
        // when & then
        assertThatThrownBy(() -> commentService.createComment(memberId, zoneId, postId, null, "   "))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    // ===================== updateComment: 원 댓글 / 대댓글 =====================

    @Test
    @DisplayName("작성자 본인이 현재 위치 Zone의 댓글을 수정하면 본문과 updated_at이 갱신되고 created_at은 유지된다.")
    void updateComment_owner_updatesContentAndUpdatedAt() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when
        commentService.updateComment(memberId, zoneId, commentId, "수정된 댓글");

        // then
        Map<String, Object> row = findComment(commentId);
        assertThat(row.get("content")).isEqualTo("수정된 댓글");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat(row.get("created_at")).isEqualTo(NOW);
        assertThat((LocalDateTime) row.get("updated_at")).isNotEqualTo(NOW);
    }

    @Test
    @DisplayName("작성자 본인이 대댓글을 수정하면 본문만 바뀌고 부모 댓글 ID는 유지된다.")
    void updateComment_reply_keepsParentCommentId() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");

        // when
        commentService.updateComment(memberId, zoneId, replyId, "수정된 대댓글");

        // then
        Map<String, Object> row = findComment(replyId);
        assertThat(row.get("content")).isEqualTo("수정된 대댓글");
        assertThat(row.get("parent_comment_id")).isEqualTo(rootId);
    }

    @Test
    @DisplayName("댓글을 수정해도 같은 게시글의 다른 댓글 본문은 바뀌지 않는다.")
    void updateComment_owner_keepsOtherComments() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Long otherCommentId = insertComment(postId, null, "ACTIVE");

        // when
        commentService.updateComment(memberId, zoneId, commentId, "수정된 댓글");

        // then
        Map<String, Object> row = findComment(otherCommentId);
        assertThat(row.get("content")).isEqualTo("댓글 본문");
        assertThat(row.get("updated_at")).isEqualTo(NOW);
    }

    @Test
    @DisplayName("본문이 정확히 500자이면 댓글이 정상 수정된다.")
    void updateComment_content500_updatesContent() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String content = "가".repeat(500);

        // when
        commentService.updateComment(memberId, zoneId, commentId, content);

        // then
        assertThat(findComment(commentId).get("content")).isEqualTo(content);
    }

    // ===================== updateComment: 작성자·Zone·대상 검증 =====================

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 수정하면 NOT_COMMENT_OWNER 예외가 발생하고 본문이 유지된다.")
    void updateComment_notOwner_throwsNotCommentOwner() {
        // given
        Long otherMemberId = insertMember("member2", "ACTIVE");
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(otherMemberId, zoneId, commentId, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_COMMENT_OWNER);
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 ZONE_MISMATCH 예외가 발생하고 본문이 유지된다.")
    void updateComment_otherZone_throwsZoneMismatch() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, otherZoneId, commentId, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }

    @Test
    @DisplayName("삭제된 댓글을 수정하면 댓글 NOT_FOUND 예외가 발생하고 본문이 유지된다.")
    void updateComment_deletedComment_throwsCommentNotFound() {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, zoneId, deletedCommentId, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
        assertThat(findComment(deletedCommentId).get("content")).isEqualTo("댓글 본문");
    }

    @Test
    @DisplayName("존재하지 않는 댓글을 수정하면 댓글 NOT_FOUND 예외가 발생한다.")
    void updateComment_notExistingComment_throwsCommentNotFound() {
        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, zoneId, 999L, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("삭제된 게시글의 ACTIVE 댓글을 수정하면 게시글 NOT_FOUND 예외가 발생한다.")
    void updateComment_deletedPost_throwsPostNotFound() {
        // given
        Long deletedPostId = insertPost(memberId, zoneId, "DELETED");
        Long commentId = insertComment(deletedPostId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, zoneId, commentId, "수정된 댓글"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== updateComment: 본문 검증 =====================

    @Test
    @DisplayName("본문이 500자를 초과하면 INVALID_CONTENT 예외가 발생하고 본문이 유지된다.")
    void updateComment_contentOver500_throwsInvalidContent() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        String content = "가".repeat(501);

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, zoneId, commentId, content))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
        assertThat(findComment(commentId).get("content")).isEqualTo("댓글 본문");
    }

    @Test
    @DisplayName("본문이 공백만으로 이루어져 있으면 INVALID_CONTENT 예외가 발생한다.")
    void updateComment_blankContent_throwsInvalidContent() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.updateComment(memberId, zoneId, commentId, "   "))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.INVALID_CONTENT);
    }

    // ===================== deleteComment: 원 댓글 / 대댓글 =====================

    @Test
    @DisplayName("작성자 본인이 원 댓글을 삭제하면 원 댓글과 하위 대댓글이 모두 DELETED로 바뀐다.")
    void deleteComment_rootComment_deletesRootAndReplies() {
        // given
        Long otherMemberId = insertMember("member2", "ACTIVE");
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long myReplyId = insertComment(postId, rootId, "ACTIVE");
        Long otherReplyId = insertComment(postId, rootId, otherMemberId, "ACTIVE");

        // when
        commentService.deleteComment(memberId, zoneId, rootId);

        // then
        assertThat(findComment(rootId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(myReplyId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(otherReplyId).get("status")).isEqualTo("DELETED");
    }

    @Test
    @DisplayName("원 댓글을 삭제하면 하위 대댓글의 updated_at이 원 댓글의 삭제 시각과 같게 갱신된다.")
    void deleteComment_rootComment_repliesShareDeletedAt() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");

        // when
        commentService.deleteComment(memberId, zoneId, rootId);

        // then
        Object rootUpdatedAt = findComment(rootId).get("updated_at");
        assertThat(rootUpdatedAt).isNotEqualTo(NOW);
        assertThat(findComment(replyId).get("updated_at")).isEqualTo(rootUpdatedAt);
    }

    @Test
    @DisplayName("원 댓글을 삭제해도 다른 원 댓글과 그 대댓글은 삭제되지 않는다.")
    void deleteComment_rootComment_keepsOtherRootAndReplies() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long otherRootId = insertComment(postId, null, "ACTIVE");
        Long otherReplyId = insertComment(postId, otherRootId, "ACTIVE");

        // when
        commentService.deleteComment(memberId, zoneId, rootId);

        // then
        assertThat(findComment(otherRootId).get("status")).isEqualTo("ACTIVE");
        assertThat(findComment(otherReplyId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("작성자 본인이 대댓글을 삭제하면 해당 대댓글만 DELETED로 바뀌고 원 댓글과 다른 대댓글은 유지된다.")
    void deleteComment_reply_deletesOnlyReply() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, rootId, "ACTIVE");
        Long otherReplyId = insertComment(postId, rootId, "ACTIVE");

        // when
        commentService.deleteComment(memberId, zoneId, replyId);

        // then
        assertThat(findComment(replyId).get("status")).isEqualTo("DELETED");
        assertThat(findComment(rootId).get("status")).isEqualTo("ACTIVE");
        assertThat(findComment(otherReplyId).get("status")).isEqualTo("ACTIVE");
    }

    // ===================== deleteComment: 작성자·Zone·대상 검증 =====================

    @Test
    @DisplayName("작성자가 아닌 회원이 댓글을 삭제하면 NOT_COMMENT_OWNER 예외가 발생하고 댓글이 유지된다.")
    void deleteComment_notOwner_throwsNotCommentOwner() {
        // given
        Long otherMemberId = insertMember("member2", "ACTIVE");
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.deleteComment(otherMemberId, zoneId, commentId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_COMMENT_OWNER);
        assertThat(findComment(commentId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 ZONE_MISMATCH 예외가 발생하고 댓글이 유지된다.")
    void deleteComment_otherZone_throwsZoneMismatch() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.deleteComment(memberId, otherZoneId, commentId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(findComment(commentId).get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("이미 삭제된 댓글을 삭제하면 댓글 NOT_FOUND 예외가 발생한다.")
    void deleteComment_deletedComment_throwsCommentNotFound() {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");

        // when & then
        assertThatThrownBy(() -> commentService.deleteComment(memberId, zoneId, deletedCommentId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 댓글을 삭제하면 댓글 NOT_FOUND 예외가 발생한다.")
    void deleteComment_notExistingComment_throwsCommentNotFound() {
        // when & then
        assertThatThrownBy(() -> commentService.deleteComment(memberId, zoneId, 999L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommentError.NOT_FOUND);
    }

    @Test
    @DisplayName("삭제된 게시글의 ACTIVE 댓글을 삭제하면 게시글 NOT_FOUND 예외가 발생한다.")
    void deleteComment_deletedPost_throwsPostNotFound() {
        // given
        Long deletedPostId = insertPost(memberId, zoneId, "DELETED");
        Long commentId = insertComment(deletedPostId, null, "ACTIVE");

        // when & then
        assertThatThrownBy(() -> commentService.deleteComment(memberId, zoneId, commentId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== 주민/방문객 구분 =====================

    @Test
    @DisplayName("등록 동네가 현재 위치 Zone과 같은 회원이 댓글을 작성하면 RESIDENT로 저장된다.")
    void createComment_registeredZoneMatches_savesResident() {
        // when
        Long commentId = commentService.createComment(memberId, zoneId, postId, null, "주민 댓글");

        // then
        assertThat(findComment(commentId).get("resident_type")).isEqualTo("RESIDENT");
    }

    @Test
    @DisplayName("등록 동네가 현재 위치 Zone과 다른 회원이 댓글을 작성하면 VISITOR로 저장된다.")
    void createComment_registeredZoneDiffers_savesVisitor() {
        // given
        Long visitorId = insertMember("visitor", "ACTIVE");
        updateMemberZone(visitorId, otherZoneId);

        // when
        Long commentId = commentService.createComment(visitorId, zoneId, postId, null, "방문객 댓글");

        // then
        assertThat(findComment(commentId).get("resident_type")).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("서울 비거주 회원이 주민의 댓글에 대댓글을 작성하면 VISITOR로 저장된다.")
    void createComment_replyByNonSeoulMember_savesVisitor() {
        // given
        Long rootId = insertComment(postId, null, "ACTIVE");
        Long visitorId = insertMember("visitor", "ACTIVE");
        updateMemberZone(visitorId, null);

        // when
        Long replyId = commentService.createComment(visitorId, zoneId, postId, rootId, "방문객 대댓글");

        // then
        assertThat(findComment(replyId).get("resident_type")).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("작성자가 등록 동네를 바꾼 뒤 댓글을 조회해도 작성 당시의 주민/방문객 구분을 반환한다.")
    void getComments_authorZoneChanged_returnsResidentTypeAtCreation() {
        // given
        Long visitorId = insertMember("visitor", "ACTIVE");
        updateMemberZone(visitorId, null);
        Long rootId = commentService.createComment(memberId, zoneId, postId, null, "주민 댓글");
        commentService.createComment(visitorId, zoneId, postId, rootId, "방문객 대댓글");
        updateMemberZone(memberId, otherZoneId);
        updateMemberZone(visitorId, zoneId);

        // when
        CommentResponse root = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(root.residentType()).isEqualTo(ResidentType.RESIDENT);
        assertThat(root.replies()).extracting(CommentReplyResponse::residentType)
                .containsExactly(ResidentType.VISITOR);
    }

    @Test
    @DisplayName("작성자가 등록 동네를 바꾼 뒤 댓글을 수정해도 작성 당시의 주민/방문객 구분이 유지된다.")
    void updateComment_authorZoneChanged_keepsResidentType() {
        // given
        Long visitorId = insertMember("visitor", "ACTIVE");
        updateMemberZone(visitorId, null);
        Long commentId = commentService.createComment(visitorId, zoneId, postId, null, "방문객 댓글");
        updateMemberZone(visitorId, zoneId);

        // when
        commentService.updateComment(visitorId, zoneId, commentId, "수정된 댓글");

        // then
        assertThat(findComment(commentId).get("resident_type")).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("작성자가 탈퇴한 뒤 댓글을 조회해도 작성 당시의 주민/방문객 구분을 반환한다.")
    void getComments_withdrawnAuthor_returnsResidentTypeAtCreation() {
        // given
        Long writerId = insertMember("writer", "ACTIVE");
        commentService.createComment(writerId, zoneId, postId, null, "주민 댓글");
        jdbcTemplate.update("UPDATE member SET status = 'INACTIVE' WHERE member_id = ?", writerId);

        // when
        CommentResponse comment = commentService.getComments(memberId, zoneId, postId).comments().getFirst();

        // then
        assertThat(comment.authorNickname()).isEqualTo("탈퇴한 회원");
        assertThat(comment.residentType()).isEqualTo(ResidentType.RESIDENT);
    }

    // ===================== 테스트 데이터 헬퍼 =====================

    private void updateMemberZone(Long targetMemberId, Long newZoneId) {
        jdbcTemplate.update("UPDATE member SET zone_id = ? WHERE member_id = ?", newZoneId, targetMemberId);
    }

    private Map<String, Object> findComment(Long commentId) {
        return jdbcTemplate.queryForMap(
                "SELECT post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at FROM comment WHERE comment_id = ?",
                commentId);
    }

    private long countComments(Long targetPostId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM comment WHERE post_id = ?", Long.class, targetPostId);
    }

    private Long insertZone(String zoneName) {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName,
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMember(String nickname, String status) {
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", zoneId, status, NOW, NOW
        );
    }

    private Long insertPost(Long writerId, Long targetZoneId, String status) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", targetZoneId, "게시글 본문", 37.4979, 127.0276, status, NOW, NOW
        );
    }

    private Long insertComment(Long targetPostId, Long parentCommentId, String status) {
        return insertComment(targetPostId, parentCommentId, memberId, status);
    }

    private Long insertComment(Long targetPostId, Long parentCommentId, Long writerId, String status) {
        return insertComment(targetPostId, parentCommentId, writerId, status, NOW, NOW);
    }

    private Long insertComment(
            Long targetPostId,
            Long parentCommentId,
            Long writerId,
            String status,
            LocalDateTime createdAt,
            LocalDateTime updatedAt
    ) {
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'RESIDENT', ?, ?, ?, ?, ?)
                """,
                targetPostId, writerId, parentCommentId, "댓글 본문", status, createdAt, updatedAt
        );
    }

    private Long insertAndReturnKey(String sql, Object... args) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < args.length; i++) {
                ps.setObject(i + 1, args[i]);
            }
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}