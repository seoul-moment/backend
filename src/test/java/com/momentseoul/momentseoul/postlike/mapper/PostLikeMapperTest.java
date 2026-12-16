package com.momentseoul.momentseoul.postlike.mapper;

import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.postlike.domain.PostLike;
import com.momentseoul.momentseoul.support.RepositoryTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.context.jdbc.Sql;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@RepositoryTest
@RequiredArgsConstructor
@Sql(
        scripts = {"/sql/zone-schema.sql", "/sql/post-like-test-schema.sql"},
        executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS
)
class PostLikeMapperTest {

    private final PostLikeMapper postLikeMapper;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long postId;
    private Long otherPostId;
    private Long memberId;
    private Long otherMemberId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone();
        memberId = insertMember("member1");
        otherMemberId = insertMember("member2");
        postId = insertPost(memberId, zoneId);
        otherPostId = insertPost(otherMemberId, zoneId);
    }

    @Test
    @DisplayName("좋아요를 저장하면 PK가 채번되고 DB에 저장된다.")
    void save_newPostLike_persistsPostLike() {
        // given
        PostLike postLike = like(postId, memberId);

        // when
        postLikeMapper.save(postLike);

        // then
        assertThat(postLike.getPostLikeId()).isNotNull();
        Long savedCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE post_like_id = ? AND post_id = ? AND member_id = ?",
                Long.class, postLike.getPostLikeId(), postId, memberId
        );
        assertThat(savedCount).isEqualTo(1L);
    }

    @Test
    @DisplayName("같은 회원이 같은 게시글에 좋아요를 다시 저장하면 Unique 제약으로 DuplicateKeyException이 발생한다.")
    void save_duplicatePostAndMember_throwsDuplicateKeyException() {
        // given
        postLikeMapper.save(like(postId, memberId));

        // when & then
        assertThatThrownBy(() -> postLikeMapper.save(like(postId, memberId)))
                .isInstanceOf(DuplicateKeyException.class)
                .hasMessageContaining("uk_post_like_post_member");
        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("서로 다른 회원이 같은 게시글에 좋아요를 저장하면 모두 저장된다.")
    void save_differentMembersOnSamePost_persistsAll() {
        // given
        postLikeMapper.save(like(postId, memberId));

        // when
        postLikeMapper.save(like(postId, otherMemberId));

        // then
        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
        assertThat(countPostLikes(postId, otherMemberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("회원이 좋아요를 누른 게시글이면 존재 여부 조회 결과가 true이다.")
    void existsByPostIdAndMemberId_liked_returnsTrue() {
        // given
        postLikeMapper.save(like(postId, memberId));

        // when
        boolean exists = postLikeMapper.existsByPostIdAndMemberId(postId, memberId);

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("회원이 좋아요를 누르지 않은 게시글이면 존재 여부 조회 결과가 false이다.")
    void existsByPostIdAndMemberId_notLiked_returnsFalse() {
        // given
        postLikeMapper.save(like(postId, otherMemberId));

        // when
        boolean exists = postLikeMapper.existsByPostIdAndMemberId(postId, memberId);

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("게시글별 좋아요 수를 조회하면 해당 게시글의 좋아요 수만 반환한다.")
    void countByPostId_returnsCountOfTargetPostOnly() {
        // given
        postLikeMapper.save(like(postId, memberId));
        postLikeMapper.save(like(postId, otherMemberId));
        postLikeMapper.save(like(otherPostId, memberId));

        // when
        long count = postLikeMapper.countByPostId(postId);

        // then
        assertThat(count).isEqualTo(2L);
    }

    @Test
    @DisplayName("좋아요가 없는 게시글의 좋아요 수를 조회하면 0을 반환한다.")
    void countByPostId_noLikes_returnsZero() {
        // given
        postLikeMapper.save(like(otherPostId, memberId));

        // when
        long count = postLikeMapper.countByPostId(postId);

        // then
        assertThat(count).isZero();
    }

    @Test
    @DisplayName("게시글 ID와 회원 ID로 좋아요를 삭제하면 해당 좋아요만 DB에서 삭제된다.")
    void deleteByPostIdAndMemberId_deletesTargetPostLikeOnly() {
        // given
        postLikeMapper.save(like(postId, memberId));
        postLikeMapper.save(like(postId, otherMemberId));

        // when
        int deletedCount = postLikeMapper.deleteByPostIdAndMemberId(postId, memberId);

        // then
        assertThat(deletedCount).isEqualTo(1);
        assertThat(countPostLikes(postId, memberId)).isZero();
        assertThat(countPostLikes(postId, otherMemberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("좋아요를 누르지 않은 게시글에 대해 삭제하면 삭제 건수가 0이다.")
    void deleteByPostIdAndMemberId_notLiked_returnsZero() {
        // given
        postLikeMapper.save(like(postId, otherMemberId));

        // when
        int deletedCount = postLikeMapper.deleteByPostIdAndMemberId(postId, memberId);

        // then
        assertThat(deletedCount).isZero();
        assertThat(countPostLikes(postId, otherMemberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("회원 ID로 좋아요를 일괄 삭제하면 해당 회원의 좋아요만 모두 DB에서 삭제된다.")
    void deleteAllByMemberId_deletesAllPostLikesOfMemberOnly() {
        // given
        postLikeMapper.save(like(postId, memberId));
        postLikeMapper.save(like(otherPostId, memberId));
        postLikeMapper.save(like(postId, otherMemberId));

        // when
        int deletedCount = postLikeMapper.deleteAllByMemberId(memberId);

        // then
        assertThat(deletedCount).isEqualTo(2);
        Long remainingOfMember = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, memberId
        );
        assertThat(remainingOfMember).isZero();
        assertThat(countPostLikes(postId, otherMemberId)).isEqualTo(1L);
    }

    private PostLike like(Long postId, Long memberId) {
        Post post = Post.create(memberId, ResidentType.RESIDENT, zoneId, "게시글 본문", 37.4979, 127.0276);
        ReflectionTestUtils.setField(post, "postId", postId);
        return PostLike.create(post, memberId, zoneId);
    }

    private long countPostLikes(Long postId, Long memberId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE post_id = ? AND member_id = ?",
                Long.class, postId, memberId
        );
    }

    private Long insertZone() {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                "강남구",
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMember(String nickname) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "https://cdn.momentseoul.com/default.png",
                "2000-01-01", "MALE", "ACTIVE", now, now
        );
    }

    private Long insertPost(Long writerId, Long zoneId) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", 37.4979, 127.0276, "ACTIVE", now, now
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