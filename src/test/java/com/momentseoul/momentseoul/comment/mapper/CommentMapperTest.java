package com.momentseoul.momentseoul.comment.mapper;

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

import static org.assertj.core.api.Assertions.assertThat;

@RepositoryTest
@RequiredArgsConstructor
class CommentMapperTest {

    private static final LocalDateTime CREATED_AT = LocalDateTime.of(2026, 12, 17, 10, 0);
    private static final LocalDateTime DELETED_AT = LocalDateTime.of(2026, 12, 18, 10, 0);

    private final CommentMapper commentMapper;
    private final JdbcTemplate jdbcTemplate;

    private Long memberId;
    private Long postId;

    @BeforeEach
    void setUp() {
        Long zoneId = insertZone("강남구");
        memberId = insertMember("member1");
        postId = insertPost(memberId, zoneId);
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
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?)
                """,
                postId, memberId, parentCommentId, "댓글 본문", status, CREATED_AT, CREATED_AT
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