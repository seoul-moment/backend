package com.momentseoul.momentseoul.comment.service;

import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CoreException;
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

    // ===================== 테스트 데이터 헬퍼 =====================

    private Map<String, Object> findComment(Long commentId) {
        return jdbcTemplate.queryForMap(
                "SELECT post_id, member_id, parent_comment_id, content, status FROM comment WHERE comment_id = ?",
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
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                targetPostId, memberId, parentCommentId, "댓글 본문", status, NOW, NOW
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