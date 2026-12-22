package com.momentseoul.momentseoul.postlike.controller;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ApiTest
@RequiredArgsConstructor
class PostLikeControllerTest {

    // 강남구 / 마포구 내부 좌표 (zone-data.sql 실제 경계 기준)
    private static final String GANGNAM_LAT = "37.4981";
    private static final String GANGNAM_LNG = "127.0285";
    private static final String MAPO_LAT = "37.5663";
    private static final String MAPO_LNG = "126.9019";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    private Long gangnamZoneId;
    private Long memberId;
    private Long writerId;
    private Long postId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnamZoneId = findZoneId("강남구");
        memberId = insertMember("member1", gangnamZoneId);
        writerId = insertMember("writer1", gangnamZoneId);
        postId = insertPost(writerId, gangnamZoneId, "ACTIVE");
        accessToken = jwtTokenProvider.issueAccessToken(memberId);
    }

    // ===================== POST /api/v1/posts/{postId}/likes =====================

    @Test
    @DisplayName("좋아요를 누르지 않은 게시글에 요청하면 200 OK와 liked true, likeCount 1을 반환하고 DB에 좋아요가 저장된다.")
    void toggleLike_notLiked_returnsLikedAndSavesPostLike() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.likeCount").value(1));

        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("이미 좋아요를 누른 게시글에 다시 요청하면 200 OK와 liked false, likeCount 0을 반환하고 DB에서 좋아요가 삭제된다.")
    void toggleLike_alreadyLiked_returnsUnlikedAndDeletesPostLike() throws Exception {
        // given
        insertPostLike(postId, memberId);

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.liked").value(false))
                .andExpect(jsonPath("$.data.likeCount").value(0));

        assertThat(countPostLikes(postId, memberId)).isZero();
    }

    @Test
    @DisplayName("다른 회원의 좋아요가 있는 게시글에 좋아요를 누르면 전체 좋아요 수를 반환한다.")
    void toggleLike_otherMemberLiked_returnsTotalLikeCount() throws Exception {
        // given
        insertPostLike(postId, writerId);

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.liked").value(true))
                .andExpect(jsonPath("$.data.likeCount").value(2));

        assertThat(countPostLikes(postId)).isEqualTo(2L);
    }

    @Test
    @DisplayName("다른 Zone에서 게시글에 좋아요를 요청하면 403 상태와 P_005 에러를 반환하고 좋아요가 저장되지 않는다.")
    void toggleLike_otherZone_returns403() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));

        assertThat(countPostLikes(postId, memberId)).isZero();
    }

    @Test
    @DisplayName("다른 Zone에서 좋아요 취소를 요청하면 403 상태와 P_005 에러를 반환하고 좋아요가 유지된다.")
    void toggleLike_otherZoneWhenLiked_returns403AndKeepsLike() throws Exception {
        // given
        insertPostLike(postId, memberId);

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));

        assertThat(countPostLikes(postId, memberId)).isEqualTo(1L);
    }

    @Test
    @DisplayName("삭제된 게시글에 좋아요를 요청하면 404 상태와 P_003 에러를 반환하고 좋아요가 저장되지 않는다.")
    void toggleLike_deletedPost_returns404() throws Exception {
        // given
        Long deletedPostId = insertPost(writerId, gangnamZoneId, "DELETED");

        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", deletedPostId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));

        assertThat(countPostLikes(deletedPostId, memberId)).isZero();
    }

    @Test
    @DisplayName("위치 헤더 없이 좋아요를 요청하면 400 상태와 Z_001 에러를 반환한다.")
    void toggleLike_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 좋아요를 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void toggleLike_unauthenticated_returns401() throws Exception {
        // when & then
        mockMvc.perform(post("/api/v1/posts/{postId}/likes", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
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

    private Long findZoneId(String zoneName) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName);
    }

    private Long insertMember(String nickname, Long zoneId) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", zoneId, "ACTIVE", now, now
        );
    }

    private Long insertPost(Long postWriterId, Long zoneId, String status) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                postWriterId, "RESIDENT", zoneId, "게시글 본문", 37.4981, 127.0285, status, now, now
        );
    }

    private Long insertPostLike(Long targetPostId, Long likerId) {
        return insertAndReturnKey(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                targetPostId, likerId, LocalDateTime.now()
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
