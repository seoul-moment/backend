package com.momentseoul.momentseoul.comment.mapper;

import com.momentseoul.momentseoul.comment.domain.Comment;
import com.momentseoul.momentseoul.comment.domain.CommentStatus;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.support.RepositoryTest;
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
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@RepositoryTest
@RequiredArgsConstructor
class CommentMapperTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 17, 10, 0);
    private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 18, 10, 0);

    private final CommentMapper commentMapper;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long memberId;
    private Long postId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        memberId = insertMember("member1");
        postId = insertPost(memberId, zoneId);
    }

    // ===================== save =====================

    @Test
    @DisplayName("원 댓글을 저장하면 생성된 댓글 ID가 채워지고 부모 댓글 없이 ACTIVE 상태로 저장된다.")
    void save_rootComment_persistsWithGeneratedId() {
        // given
        Comment comment = Comment.create(postId, memberId, ResidentType.VISITOR, "여기 붕어빵 맛있어요");

        // when
        commentMapper.save(comment);

        // then
        assertThat(comment.getCommentId()).isNotNull();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT post_id, member_id, resident_type, parent_comment_id, content, status FROM comment WHERE comment_id = ?",
                comment.getCommentId());
        assertThat(row.get("post_id")).isEqualTo(postId);
        assertThat(row.get("member_id")).isEqualTo(memberId);
        assertThat(row.get("resident_type")).isEqualTo("VISITOR");
        assertThat(row.get("parent_comment_id")).isNull();
        assertThat(row.get("content")).isEqualTo("여기 붕어빵 맛있어요");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("대댓글을 저장하면 부모 댓글 ID가 원 댓글 ID로 저장된다.")
    void save_reply_persistsParentCommentId() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        Comment parent = commentMapper.findById(parentId).orElseThrow();
        Comment reply = Comment.createReply(postId, memberId, ResidentType.VISITOR, "저도 가봤어요", parent);

        // when
        commentMapper.save(reply);

        // then
        Long savedParentId = jdbcTemplate.queryForObject(
                "SELECT parent_comment_id FROM comment WHERE comment_id = ?", Long.class, reply.getCommentId());
        assertThat(savedParentId).isEqualTo(parentId);
    }

    // ===================== findAllByPostId: 주민/방문객 구분 =====================

    @Test
    @DisplayName("게시글의 댓글 목록을 조회하면 저장된 주민/방문객 구분을 함께 반환한다.")
    void findAllByPostId_returnsResidentType() {
        // given
        commentMapper.save(Comment.create(postId, memberId, ResidentType.RESIDENT, "주민 댓글"));
        commentMapper.save(Comment.create(postId, memberId, ResidentType.VISITOR, "방문객 댓글"));

        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).extracting(Comment::getResidentType)
                .containsExactlyInAnyOrder(ResidentType.RESIDENT, ResidentType.VISITOR);
    }

    // ===================== findById =====================

    @Test
    @DisplayName("ACTIVE 댓글 ID로 조회하면 댓글 정보를 반환한다.")
    void findById_activeComment_returnsComment() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        Long replyId = insertComment(postId, parentId, "ACTIVE");

        // when
        Optional<Comment> found = commentMapper.findById(replyId);

        // then
        assertThat(found).isPresent();
        Comment comment = found.get();
        assertThat(comment.getCommentId()).isEqualTo(replyId);
        assertThat(comment.getPostId()).isEqualTo(postId);
        assertThat(comment.getMemberId()).isEqualTo(memberId);
        assertThat(comment.getResidentType()).isEqualTo(ResidentType.RESIDENT);
        assertThat(comment.getParentCommentId()).isEqualTo(parentId);
        assertThat(comment.getContent()).isEqualTo("댓글 본문");
        assertThat(comment.getStatus()).isEqualTo(CommentStatus.ACTIVE);
        assertThat(comment.getCreatedAt()).isEqualTo(CREATED_AT);
        assertThat(comment.getUpdatedAt()).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("삭제된 댓글 ID로 조회하면 빈 Optional을 반환한다.")
    void findById_deletedComment_returnsEmpty() {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");

        // when
        Optional<Comment> found = commentMapper.findById(deletedCommentId);

        // then
        assertThat(found).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 댓글 ID로 조회하면 빈 Optional을 반환한다.")
    void findById_notExistingComment_returnsEmpty() {
        // when
        Optional<Comment> found = commentMapper.findById(999L);

        // then
        assertThat(found).isEmpty();
    }

    // ===================== findAllByPostId =====================

    @Test
    @DisplayName("게시글의 ACTIVE 원 댓글과 대댓글을 작성 일시 오름차순으로 모두 조회한다.")
    void findAllByPostId_activeComments_returnsInCreatedOrder() {
        // given
        Long laterRootId = insertComment(postId, null, "ACTIVE", CREATED_AT.plusMinutes(10));
        Long earlierRootId = insertComment(postId, null, "ACTIVE", CREATED_AT);
        Long replyId = insertComment(postId, earlierRootId, "ACTIVE", CREATED_AT.plusMinutes(5));

        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).extracting(Comment::getCommentId)
                .containsExactly(earlierRootId, replyId, laterRootId);
    }

    @Test
    @DisplayName("작성 일시가 같으면 댓글 ID 오름차순으로 조회한다.")
    void findAllByPostId_sameCreatedAt_returnsInCommentIdOrder() {
        // given
        Long firstId = insertComment(postId, null, "ACTIVE", CREATED_AT);
        Long secondId = insertComment(postId, null, "ACTIVE", CREATED_AT);

        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).extracting(Comment::getCommentId)
                .containsExactly(firstId, secondId);
    }

    @Test
    @DisplayName("삭제된 댓글은 조회 결과에서 제외한다.")
    void findAllByPostId_deletedComment_excludesDeleted() {
        // given
        Long activeId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, null, "DELETED");

        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).extracting(Comment::getCommentId).containsExactly(activeId);
    }

    @Test
    @DisplayName("다른 게시글의 댓글은 조회 결과에서 제외한다.")
    void findAllByPostId_otherPostComment_excludesOtherPost() {
        // given
        Long otherPostId = insertPost(memberId, zoneId);
        Long commentId = insertComment(postId, null, "ACTIVE");
        insertComment(otherPostId, null, "ACTIVE");

        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).extracting(Comment::getCommentId).containsExactly(commentId);
    }

    @Test
    @DisplayName("댓글이 없는 게시글이면 빈 목록을 반환한다.")
    void findAllByPostId_noComment_returnsEmptyList() {
        // when
        List<Comment> comments = commentMapper.findAllByPostId(postId);

        // then
        assertThat(comments).isEmpty();
    }

    // ===================== updateStatus =====================

    @Test
    @DisplayName("삭제한 댓글의 상태를 반영하면 status가 DELETED로 바뀌고 updated_at이 갱신된다.")
    void updateStatus_deletedComment_changesStatusAndUpdatedAt() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Comment comment = commentMapper.findById(commentId).orElseThrow();
        comment.delete(memberId);

        // when
        commentMapper.updateStatus(comment);

        // then
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT status, updated_at FROM comment WHERE comment_id = ?", commentId);
        assertThat(row.get("status")).isEqualTo("DELETED");
        assertThat((LocalDateTime) row.get("updated_at")).isAfter(CREATED_AT);
    }

    @Test
    @DisplayName("댓글 상태를 반영해도 같은 게시글의 다른 댓글 상태는 바뀌지 않는다.")
    void updateStatus_deletedComment_doesNotAffectOtherComments() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Long otherCommentId = insertComment(postId, null, "ACTIVE");
        Comment comment = commentMapper.findById(commentId).orElseThrow();
        comment.delete(memberId);

        // when
        commentMapper.updateStatus(comment);

        // then
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM comment WHERE comment_id = ?", String.class, otherCommentId);
        assertThat(status).isEqualTo("ACTIVE");
    }

    // ===================== updateContent =====================

    @Test
    @DisplayName("수정한 댓글의 본문을 반영하면 content와 updated_at이 갱신되고 1건이 반영된다.")
    void updateContent_updatedComment_changesContentAndUpdatedAt() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Comment comment = commentMapper.findById(commentId).orElseThrow();
        comment.update(memberId, "수정된 댓글");

        // when
        int updated = commentMapper.updateContent(comment);

        // then
        assertThat(updated).isEqualTo(1);
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT content, status, created_at, updated_at FROM comment WHERE comment_id = ?", commentId);
        assertThat(row.get("content")).isEqualTo("수정된 댓글");
        assertThat(row.get("status")).isEqualTo("ACTIVE");
        assertThat((LocalDateTime) row.get("created_at")).isEqualTo(CREATED_AT);
        assertThat((LocalDateTime) row.get("updated_at")).isAfter(CREATED_AT);
    }

    @Test
    @DisplayName("댓글 본문을 반영해도 같은 게시글의 다른 댓글 본문은 바뀌지 않는다.")
    void updateContent_updatedComment_doesNotAffectOtherComments() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Long otherCommentId = insertComment(postId, null, "ACTIVE");
        Comment comment = commentMapper.findById(commentId).orElseThrow();
        comment.update(memberId, "수정된 댓글");

        // when
        commentMapper.updateContent(comment);

        // then
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT content, updated_at FROM comment WHERE comment_id = ?", otherCommentId);
        assertThat(row.get("content")).isEqualTo("댓글 본문");
        assertThat((LocalDateTime) row.get("updated_at")).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("조회 이후 삭제된 댓글은 본문 반영 대상에서 제외되어 content와 updated_at이 유지된다.")
    void updateContent_deletedAfterRead_keepsContentAndUpdatedAt() {
        // given
        Long commentId = insertComment(postId, null, "ACTIVE");
        Comment comment = commentMapper.findById(commentId).orElseThrow();
        comment.update(memberId, "수정된 댓글");
        jdbcTemplate.update("UPDATE comment SET status = 'DELETED' WHERE comment_id = ?", commentId);

        // when
        int updated = commentMapper.updateContent(comment);

        // then
        assertThat(updated).isZero();
        Map<String, Object> row = jdbcTemplate.queryForMap(
                "SELECT content, updated_at FROM comment WHERE comment_id = ?", commentId);
        assertThat(row.get("content")).isEqualTo("댓글 본문");
        assertThat((LocalDateTime) row.get("updated_at")).isEqualTo(CREATED_AT);
    }

    // ===================== deleteAllByParentCommentId =====================

    @Test
    @DisplayName("원 댓글의 대댓글을 모두 DELETED로 바꾸고 updated_at을 갱신한다.")
    void deleteAllByParentCommentId_replies_changesAllToDeleted() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, parentId, "ACTIVE");
        insertComment(postId, parentId, "ACTIVE");

        // when
        int deleted = commentMapper.deleteAllByParentCommentId(parentId, DELETED_AT);

        // then
        assertThat(deleted).isEqualTo(2);
        List<String> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM comment WHERE parent_comment_id = ?", String.class, parentId);
        List<LocalDateTime> updatedAts = jdbcTemplate.queryForList(
                "SELECT updated_at FROM comment WHERE parent_comment_id = ?", LocalDateTime.class, parentId);
        assertThat(statuses).containsOnly("DELETED");
        assertThat(updatedAts).containsOnly(DELETED_AT);
    }

    @Test
    @DisplayName("이미 삭제된 대댓글은 갱신 대상에서 제외되어 updated_at이 유지된다.")
    void deleteAllByParentCommentId_alreadyDeletedReply_keepsUpdatedAt() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        Long deletedReplyId = insertComment(postId, parentId, "DELETED");

        // when
        int deleted = commentMapper.deleteAllByParentCommentId(parentId, DELETED_AT);

        // then
        assertThat(deleted).isZero();
        LocalDateTime updatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM comment WHERE comment_id = ?", LocalDateTime.class, deletedReplyId);
        assertThat(updatedAt).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("다른 원 댓글의 대댓글과 원 댓글 자신은 삭제되지 않는다.")
    void deleteAllByParentCommentId_otherParentReplyAndParentItself_areNotDeleted() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        Long otherParentId = insertComment(postId, null, "ACTIVE");
        Long otherReplyId = insertComment(postId, otherParentId, "ACTIVE");

        // when
        commentMapper.deleteAllByParentCommentId(parentId, DELETED_AT);

        // then
        List<String> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM comment WHERE comment_id IN (?, ?, ?)", String.class,
                parentId, otherParentId, otherReplyId);
        assertThat(statuses).containsOnly("ACTIVE");
    }

    // ===================== deleteAllByPostId =====================

    @Test
    @DisplayName("게시글의 원 댓글과 대댓글을 모두 DELETED로 바꾸고 updated_at을 갱신한다.")
    void deleteAllByPostId_commentsAndReplies_changesAllToDeleted() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, parentId, "ACTIVE");
        insertComment(postId, null, "ACTIVE");

        // when
        int deleted = commentMapper.deleteAllByPostId(postId, DELETED_AT);

        // then
        assertThat(deleted).isEqualTo(3);
        List<String> statuses = jdbcTemplate.queryForList(
                "SELECT status FROM comment WHERE post_id = ?", String.class, postId);
        List<LocalDateTime> updatedAts = jdbcTemplate.queryForList(
                "SELECT updated_at FROM comment WHERE post_id = ?", LocalDateTime.class, postId);
        assertThat(statuses).containsOnly("DELETED");
        assertThat(updatedAts).containsOnly(DELETED_AT);
    }

    @Test
    @DisplayName("이미 삭제된 댓글은 갱신 대상에서 제외되어 updated_at이 유지된다.")
    void deleteAllByPostId_alreadyDeletedComment_keepsUpdatedAt() {
        // given
        Long deletedCommentId = insertComment(postId, null, "DELETED");

        // when
        int deleted = commentMapper.deleteAllByPostId(postId, DELETED_AT);

        // then
        assertThat(deleted).isZero();
        LocalDateTime updatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM comment WHERE comment_id = ?", LocalDateTime.class, deletedCommentId);
        assertThat(updatedAt).isEqualTo(CREATED_AT);
    }

    @Test
    @DisplayName("다른 게시글의 댓글은 삭제되지 않는다.")
    void deleteAllByPostId_otherPostComment_isNotDeleted() {
        // given
        Long otherPostId = insertPost(memberId, insertZone("마포구"));
        Long otherCommentId = insertComment(otherPostId, null, "ACTIVE");

        // when
        commentMapper.deleteAllByPostId(postId, DELETED_AT);

        // then
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM comment WHERE comment_id = ?", String.class, otherCommentId);
        assertThat(status).isEqualTo("ACTIVE");
    }

    // ===================== countByPostId =====================

    @Test
    @DisplayName("게시글의 ACTIVE 댓글과 대댓글 수를 합산하고 삭제된 댓글은 제외한다.")
    void countByPostId_activeAndDeletedComments_countsOnlyActive() {
        // given
        Long parentId = insertComment(postId, null, "ACTIVE");
        insertComment(postId, parentId, "ACTIVE");
        insertComment(postId, null, "DELETED");

        // when
        long count = commentMapper.countByPostId(postId);

        // then
        assertThat(count).isEqualTo(2);
    }

    @Test
    @DisplayName("다른 게시글의 댓글은 댓글 수에 포함되지 않는다.")
    void countByPostId_otherPostComments_areExcluded() {
        // given
        Long otherPostId = insertPost(memberId, zoneId);
        insertComment(postId, null, "ACTIVE");
        insertComment(otherPostId, null, "ACTIVE");

        // when
        long count = commentMapper.countByPostId(postId);

        // then
        assertThat(count).isEqualTo(1);
    }

    @Test
    @DisplayName("댓글이 없는 게시글이면 0을 반환한다.")
    void countByPostId_noComment_returnsZero() {
        // when
        long count = commentMapper.countByPostId(postId);

        // then
        assertThat(count).isZero();
    }

    // ===================== 테스트 데이터 헬퍼 =====================

    private Long insertZone(String zoneName) {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName,
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMember(String nickname) {
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", "ACTIVE", CREATED_AT, CREATED_AT
        );
    }

    private Long insertPost(Long writerId, Long zoneId) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", 37.4979, 127.0276, "ACTIVE", CREATED_AT, CREATED_AT
        );
    }

    private Long insertComment(Long postId, Long parentCommentId, String status) {
        return insertComment(postId, parentCommentId, status, CREATED_AT);
    }

    private Long insertComment(Long postId, Long parentCommentId, String status, LocalDateTime createdAt) {
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'RESIDENT', ?, ?, ?, ?, ?)
                """,
                postId, memberId, parentCommentId, "댓글 본문", status, createdAt, createdAt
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