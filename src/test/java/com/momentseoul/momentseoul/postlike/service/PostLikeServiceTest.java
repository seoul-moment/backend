package com.momentseoul.momentseoul.postlike.service;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.postlike.controller.dto.response.PostLikeToggleResponse;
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
import java.util.List;
import java.util.concurrent.Callable;
import java.util.concurrent.CountDownLatch;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.TimeUnit;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ServiceTest
@RequiredArgsConstructor
class PostLikeServiceTest {

    // FixedClockTestConfiguration 기준 현재 시각: 2026-12-12 09:00 (KST)
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);

    private final PostLikeService postLikeService;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long otherZoneId;
    private Long memberId;
    private Long otherMemberId;
    private Long postId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        otherZoneId = insertZone("마포구");
        memberId = insertMember("member1");
        otherMemberId = insertMember("member2");
        postId = insertPost(otherMemberId, zoneId, "ACTIVE");
    }

    // ===================== toggleLike: 좋아요 =====================

    @Test
    @DisplayName("좋아요를 누르지 않은 게시글에 요청하면 좋아요가 저장되고 좋아요 여부 true와 좋아요 수 1을 반환한다.")
    void toggleLike_notLiked_savesPostLike() {
        // when
        PostLikeToggleResponse response = postLikeService.toggleLike(memberId, zoneId, postId);

        // then
        assertThat(response.liked()).isTrue();
        assertThat(response.likeCount()).isEqualTo(1L);
        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("다른 회원의 좋아요가 있는 게시글에 좋아요를 누르면 전체 좋아요 수를 반환한다.")
    void toggleLike_otherMemberLiked_returnsTotalLikeCount() {
        // given
        insertPostLike(postId, otherMemberId);

        // when
        PostLikeToggleResponse response = postLikeService.toggleLike(memberId, zoneId, postId);

        // then
        assertThat(response.liked()).isTrue();
        assertThat(response.likeCount()).isEqualTo(2L);
        assertThat(countPostLikes(postId)).isEqualTo(2L);
    }

    // ===================== toggleLike: 좋아요 취소 =====================

    @Test
    @DisplayName("이미 좋아요를 누른 게시글에 다시 요청하면 좋아요가 삭제되고 좋아요 여부 false와 좋아요 수 0을 반환한다.")
    void toggleLike_alreadyLiked_deletesPostLike() {
        // given
        insertPostLike(postId, memberId);

        // when
        PostLikeToggleResponse response = postLikeService.toggleLike(memberId, zoneId, postId);

        // then
        assertThat(response.liked()).isFalse();
        assertThat(response.likeCount()).isZero();
        assertThat(countPostLikes(postId, memberId)).isZero();
    }

    @Test
    @DisplayName("좋아요를 취소하면 요청 회원의 좋아요만 삭제되고 다른 회원의 좋아요는 유지된다.")
    void toggleLike_alreadyLiked_keepsOtherMembersLike() {
        // given
        insertPostLike(postId, memberId);
        insertPostLike(postId, otherMemberId);

        // when
        PostLikeToggleResponse response = postLikeService.toggleLike(memberId, zoneId, postId);

        // then
        assertThat(response.liked()).isFalse();
        assertThat(response.likeCount()).isEqualTo(1L);
        assertThat(countPostLikes(postId, memberId)).isZero();
        assertThat(countPostLikes(postId, otherMemberId)).isEqualTo(1L);
    }

    // ===================== toggleLike: 게시글·Zone 검증 =====================

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 ZONE_MISMATCH 예외가 발생하고 좋아요가 저장되지 않는다.")
    void toggleLike_otherZone_throwsZoneMismatch() {
        // when & then
        assertThatThrownBy(() -> postLikeService.toggleLike(memberId, otherZoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(countPostLikes(postId, memberId)).isZero();
    }

    @Test
    @DisplayName("현재 위치 Zone과 게시글의 Zone이 다르면 좋아요 취소도 ZONE_MISMATCH 예외가 발생하고 좋아요가 유지된다.")
    void toggleLike_otherZoneWhenLiked_throwsZoneMismatchAndKeepsLike() {
        // given
        insertPostLike(postId, memberId);

        // when & then
        assertThatThrownBy(() -> postLikeService.toggleLike(memberId, otherZoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("삭제된 게시글에 좋아요를 요청하면 게시글 NOT_FOUND 예외가 발생하고 좋아요가 저장되지 않는다.")
    void toggleLike_deletedPost_throwsPostNotFound() {
        // given
        Long deletedPostId = insertPost(otherMemberId, zoneId, "DELETED");

        // when & then
        assertThatThrownBy(() -> postLikeService.toggleLike(memberId, zoneId, deletedPostId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
        assertThat(countPostLikes(deletedPostId, memberId)).isZero();
    }

    @Test
    @DisplayName("존재하지 않는 게시글에 좋아요를 요청하면 게시글 NOT_FOUND 예외가 발생한다.")
    void toggleLike_notExistingPost_throwsPostNotFound() {
        // when & then
        assertThatThrownBy(() -> postLikeService.toggleLike(memberId, zoneId, Long.MAX_VALUE))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== toggleLike: 동시 요청 =====================

    @Test
    @DisplayName("같은 회원이 같은 게시글에 동시에 좋아요를 요청해도 예외 없이 처리되고 좋아요는 최대 1건만 저장된다.")
    void toggleLike_concurrentRequests_savesAtMostOneLike() throws Exception {
        // given
        int requestCount = 2;
        CountDownLatch startLatch = new CountDownLatch(1);
        Callable<PostLikeToggleResponse> request = () -> {
            startLatch.await();
            return postLikeService.toggleLike(memberId, zoneId, postId);
        };

        // when
        List<Future<PostLikeToggleResponse>> futures;
        try (ExecutorService executor = Executors.newFixedThreadPool(requestCount)) {
            futures = List.of(executor.submit(request), executor.submit(request));
            startLatch.countDown();
            for (Future<PostLikeToggleResponse> future : futures) {
                future.get(10, TimeUnit.SECONDS);
            }
        }

        // then
        assertThat(countPostLikes(postId, memberId)).isLessThanOrEqualTo(1L);
    }

    // ===================== 테스트 헬퍼 =====================

    private long countPostLikes(Long targetPostId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE post_id = ?", Long.class, targetPostId);
    }

    private long countPostLikes(Long targetPostId, Long likerId) {
        return jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE post_id = ? AND member_id = ?",
                Long.class, targetPostId, likerId);
    }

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
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", zoneId, "ACTIVE", NOW, NOW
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

    private Long insertPostLike(Long targetPostId, Long likerId) {
        return insertAndReturnKey(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                targetPostId, likerId, NOW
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