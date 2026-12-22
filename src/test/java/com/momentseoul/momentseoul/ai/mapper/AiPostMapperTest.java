package com.momentseoul.momentseoul.ai.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.Coordinate;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.LocalDateTime;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

@RepositoryTest
@RequiredArgsConstructor
class AiPostMapperTest {

    private static final LocalDateTime SINCE = LocalDateTime.of(2026, 12, 1, 0, 0);
    private static final Coordinate CENTER = new Coordinate(37.5045, 127.0490);

    private final AiPostMapper aiPostMapper;
    private final JdbcTemplate jdbcTemplate;

    @BeforeEach
    void setUp() {
        insertZone(1L, "강남구");
        insertZone(2L, "마포구");
        jdbcTemplate.update("""
                INSERT INTO member (member_id, email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES (1, 'a@test.com', '작성자', 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """);
    }

    @Test
    @DisplayName("중심 좌표 없이 조회하면 현재 Zone의 기간 내 ACTIVE 게시글만 최신순으로 반환한다.")
    void findRecentPosts_withoutCenters_returnsRecentActivePostsInZone() {
        // given
        insertPost(1L, 1L, "ACTIVE", SINCE, CENTER.latitude());
        insertPost(2L, 1L, "ACTIVE", SINCE.plusDays(2), CENTER.latitude());
        insertPost(3L, 1L, "ACTIVE", SINCE.plusDays(1), CENTER.latitude());
        insertPost(4L, 1L, "ACTIVE", SINCE.minusSeconds(1), CENTER.latitude());
        insertPost(5L, 1L, "DELETED", SINCE.plusDays(1), CENTER.latitude());
        insertPost(6L, 2L, "ACTIVE", SINCE.plusDays(1), CENTER.latitude());

        // when
        List<Post> posts = aiPostMapper.findRecentPosts(1L, SINCE, List.of(), 500, 100);

        // then
        assertThat(posts).extracting(Post::getPostId).containsExactly(2L, 3L, 1L);
    }

    @Test
    @DisplayName("조회한 게시글에는 작성 위치 좌표가 포함되지 않는다.")
    void findRecentPosts_doesNotSelectCoordinates() {
        // given
        insertPost(1L, 1L, "ACTIVE", SINCE, CENTER.latitude());

        // when
        List<Post> posts = aiPostMapper.findRecentPosts(1L, SINCE, List.of(), 500, 100);

        // then
        assertThat(posts).singleElement().satisfies(post -> {
            assertThat(post.getContent()).isEqualTo("본문 1");
            assertThat(post.getLatitude()).isNull();
            assertThat(post.getLongitude()).isNull();
        });
    }

    @Test
    @DisplayName("중심 좌표가 있으면 반경 500m 안에서 작성된 게시글만 반환한다.")
    void findRecentPosts_withCenter_returnsPostsWithinRadius() {
        // given: 위도 0.001도는 약 111m
        insertPost(1L, 1L, "ACTIVE", SINCE, CENTER.latitude() + 0.0044);
        insertPost(2L, 1L, "ACTIVE", SINCE, CENTER.latitude() + 0.0046);

        // when
        List<Post> posts = aiPostMapper.findRecentPosts(1L, SINCE, List.of(CENTER), 500, 100);

        // then
        assertThat(posts).extracting(Post::getPostId).containsExactly(1L);
    }

    @Test
    @DisplayName("중심 좌표가 여러 개면 한 곳이라도 반경 안에 있는 게시글을 반환하고 다른 Zone의 게시글은 제외한다.")
    void findRecentPosts_withMultipleCenters_returnsPostsNearAnyCenterInZone() {
        // given
        Coordinate otherCenter = new Coordinate(CENTER.latitude() + 0.02, CENTER.longitude());
        insertPost(1L, 1L, "ACTIVE", SINCE, CENTER.latitude());
        insertPost(2L, 1L, "ACTIVE", SINCE, otherCenter.latitude());
        insertPost(3L, 1L, "ACTIVE", SINCE, CENTER.latitude() + 0.01);
        insertPost(4L, 2L, "ACTIVE", SINCE, otherCenter.latitude());

        // when
        List<Post> posts = aiPostMapper.findRecentPosts(1L, SINCE, List.of(CENTER, otherCenter), 500, 100);

        // then
        assertThat(posts).extracting(Post::getPostId).containsExactly(2L, 1L);
    }

    @Test
    @DisplayName("게시글이 조회 개수보다 많으면 최신 게시글부터 조회 개수만큼만 반환한다.")
    void findRecentPosts_moreThanLimit_returnsLatestPosts() {
        // given
        insertPost(1L, 1L, "ACTIVE", SINCE, CENTER.latitude());
        insertPost(2L, 1L, "ACTIVE", SINCE.plusDays(1), CENTER.latitude());
        insertPost(3L, 1L, "ACTIVE", SINCE.plusDays(2), CENTER.latitude());

        // when
        List<Post> posts = aiPostMapper.findRecentPosts(1L, SINCE, List.of(), 500, 2);

        // then
        assertThat(posts).extracting(Post::getPostId).containsExactly(3L, 2L);
    }

    private void insertZone(Long zoneId, String zoneName) {
        jdbcTemplate.update("""
                INSERT INTO zone (zone_id, zone_name, boundary)
                VALUES (?, ?, ST_GeomFromText('MULTIPOLYGON(((127.0 37.4, 127.1 37.4, 127.1 37.6, 127.0 37.4)))',
                4326, 'axis-order=long-lat'))
                """, zoneId, zoneName);
    }

    private void insertPost(Long postId, Long zoneId, String status, LocalDateTime createdAt, double latitude) {
        jdbcTemplate.update("""
                INSERT INTO post (post_id, member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                VALUES (?, 1, 'VISITOR', ?, ?, ?, ?, ?, ?, ?)
                """, postId, zoneId, "본문 " + postId, latitude, CENTER.longitude(), status, createdAt, createdAt);
    }
}