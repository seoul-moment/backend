package com.momentseoul.momentseoul.post.controller;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.post.controller.dto.request.PostCreateRequest;
import com.momentseoul.momentseoul.post.controller.dto.request.PostUpdateRequest;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

import javax.sql.DataSource;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.time.ZoneId;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@ApiTest
@RequiredArgsConstructor
class PostControllerTest {

    // 강남구 / 마포구 내부 좌표 (zone-data.sql 실제 경계 기준)
    private static final String GANGNAM_LAT = "37.4981";
    private static final String GANGNAM_LNG = "127.0285";
    private static final String MAPO_LAT = "37.5663";
    private static final String MAPO_LNG = "126.9019";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final StorageProperties storageProperties;
    private final ObjectMapper objectMapper;

    private Long gangnamZoneId;
    private Long memberId;
    private String accessToken;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnamZoneId = findZoneId("강남구");
        memberId = insertMember("member1", gangnamZoneId);
        accessToken = jwtTokenProvider.issueAccessToken(memberId);
    }

    // ===================== GET /api/v1/posts/availability =====================

    @Test
    @DisplayName("같은 Zone에 작성한 글이 없으면 200 OK와 작성 가능 상태를 반환한다.")
    void checkAvailability_noPost_returnsAvailable() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/availability")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(true))
                .andExpect(jsonPath("$.data.availableAt").value(nullValue()));
    }

    @Test
    @DisplayName("같은 Zone에 23시간 전 작성한 글이 있으면 200 OK와 작성 불가 상태 및 +09:00 작성 가능 시각을 반환한다.")
    void checkAvailability_postWithin24Hours_returnsUnavailableWithAvailableAt() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusHours(23);
        insertPost(memberId, gangnamZoneId, createdAt);

        // when
        MvcResult result = mockMvc.perform(get("/api/v1/posts/availability")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.available").value(false))
                .andReturn();

        // then
        String availableAt = readJson(result).path("data").path("availableAt").asString();
        assertThat(availableAt).endsWith("+09:00");
        assertThat(OffsetDateTime.parse(availableAt)).isEqualTo(toKst(createdAt.plusHours(24)));
    }

    @Test
    @DisplayName("위치 헤더 없이 작성 가능 여부를 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void checkAvailability_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/availability")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 작성 가능 여부를 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void checkAvailability_unauthenticated_returns401() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/availability")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== POST /api/v1/posts =====================

    @Test
    @DisplayName("등록 동네에서 이미지와 함께 글을 작성하면 200 OK와 postId를 반환하고 좌표·Zone·RESIDENT·이미지 순서가 저장된다.")
    void createPost_inRegisteredZoneWithImages_savesPost() throws Exception {
        // given
        List<String> imageUrls = List.of(validImageUrl("jpg"), validImageUrl("webp"));
        String body = toJson(new PostCreateRequest("강남역 앞 붕어빵 맛집 발견", imageUrls));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.postId").isNumber())
                .andReturn();

        // then
        long postId = readJson(result).path("data").path("postId").asLong();
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                "SELECT zone_id, resident_type, latitude, longitude FROM post WHERE post_id = ?", postId);
        assertThat(savedPost.get("zone_id")).isEqualTo(gangnamZoneId);
        assertThat(savedPost.get("resident_type")).isEqualTo("RESIDENT");
        assertThat(savedPost.get("latitude")).isEqualTo(Double.valueOf(GANGNAM_LAT));
        assertThat(savedPost.get("longitude")).isEqualTo(Double.valueOf(GANGNAM_LNG));

        List<String> savedUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM post_image WHERE post_id = ? ORDER BY display_order", String.class, postId);
        assertThat(savedUrls).containsExactlyElementsOf(imageUrls);
    }

    @Test
    @DisplayName("같은 Zone에 24시간 이내 작성한 글이 있으면 429 상태와 P_006 에러 및 작성 가능 시각을 반환한다.")
    void createPost_within24Hours_returns429WithAvailableAt() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusHours(23);
        insertPost(memberId, gangnamZoneId, createdAt);
        String body = toJson(new PostCreateRequest("다시 작성", List.of()));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.WRITE_COOLDOWN.getCode()))
                .andReturn();

        // then
        String availableAt = readJson(result).path("error").path("data").path("availableAt").asString();
        assertThat(availableAt).endsWith("+09:00");
        assertThat(OffsetDateTime.parse(availableAt)).isEqualTo(toKst(createdAt.plusHours(24)));
    }

    @Test
    @DisplayName("다른 Zone에 24시간 이내 작성한 글이 있어도 현재 Zone에는 작성할 수 있고 VISITOR로 저장된다.")
    void createPost_recentPostInOtherZone_savesPostAsVisitor() throws Exception {
        // given
        insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        String body = toJson(new PostCreateRequest("마포 나들이", List.of()));

        // when
        MvcResult result = mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andReturn();

        // then
        long postId = readJson(result).path("data").path("postId").asLong();
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                "SELECT zone_id, resident_type FROM post WHERE post_id = ?", postId);
        assertThat(savedPost.get("zone_id")).isEqualTo(findZoneId("마포구"));
        assertThat(savedPost.get("resident_type")).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("본문이 공백뿐이면 400 상태와 P_001 에러를 반환한다.")
    void createPost_blankContent_returns400() throws Exception {
        // given
        String body = toJson(new PostCreateRequest("   ", List.of()));

        // when & then
        mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.INVALID_CONTENT.getCode()));
    }

    @Test
    @DisplayName("이미지가 6장이면 400 상태와 P_002 에러를 반환한다.")
    void createPost_sixImages_returns400() throws Exception {
        // given
        List<String> imageUrls = List.of(
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg"),
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg")
        );
        String body = toJson(new PostCreateRequest("본문", imageUrls));

        // when & then
        mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.INVALID_IMAGE_COUNT.getCode()));
    }

    @Test
    @DisplayName("서비스 저장소가 아닌 이미지 URL이면 400 상태와 I_005 에러를 반환한다.")
    void createPost_externalImageUrl_returns400() throws Exception {
        // given
        String body = toJson(new PostCreateRequest("본문", List.of("https://evil.example.com/image.jpg")));

        // when & then
        mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.INVALID_IMAGE_URL.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 글을 작성하면 400 상태와 Z_001 에러를 반환한다.")
    void createPost_missingLocationHeader_returns400() throws Exception {
        // given
        String body = toJson(new PostCreateRequest("본문", List.of()));

        // when & then
        mockMvc.perform(post("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 글을 작성하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void createPost_unauthenticated_returns401() throws Exception {
        // given
        String body = toJson(new PostCreateRequest("본문", List.of()));

        // when & then
        mockMvc.perform(post("/api/v1/posts")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(body))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== GET /api/v1/posts =====================

    @Test
    @DisplayName("피드를 조회하면 200 OK와 현재 Zone 게시글 목록을 반환하고 작성 좌표는 응답에 포함하지 않는다.")
    void getFeed_sameZone_returnsPostsWithoutCoordinates() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        String imageUrl = validImageUrl("jpg");
        insertImage(postId, imageUrl, 0);
        insertComment(postId);

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.posts.length()").value(1))
                .andExpect(jsonPath("$.data.posts[0].postId").value(postId))
                .andExpect(jsonPath("$.data.posts[0].authorNickname").value("member1"))
                .andExpect(jsonPath("$.data.posts[0].authorProfileImageUrl").value("/images/default-profile.png"))
                .andExpect(jsonPath("$.data.posts[0].residentType").value("RESIDENT"))
                .andExpect(jsonPath("$.data.posts[0].content").value("게시글 본문"))
                .andExpect(jsonPath("$.data.posts[0].thumbnailUrl").value(imageUrl))
                .andExpect(jsonPath("$.data.posts[0].imageCount").value(1))
                .andExpect(jsonPath("$.data.posts[0].likeCount").value(0))
                .andExpect(jsonPath("$.data.posts[0].liked").value(false))
                .andExpect(jsonPath("$.data.posts[0].commentCount").value(1))
                .andExpect(jsonPath("$.data.posts[0].latitude").doesNotExist())
                .andExpect(jsonPath("$.data.posts[0].longitude").doesNotExist())
                .andExpect(jsonPath("$.data.hasNext").value(false))
                .andExpect(jsonPath("$.data.nextCursor").value(nullValue()));
    }

    @Test
    @DisplayName("피드 게시글 작성 시각을 +09:00 오프셋 형식으로 반환한다.")
    void getFeed_returnsCreatedAtWithKstOffset() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusHours(1);
        insertPost(memberId, gangnamZoneId, createdAt);

        // when
        MvcResult result = mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andReturn();

        // then
        String responseCreatedAt = readJson(result).path("data").path("posts").path(0).path("createdAt").asString();
        assertThat(responseCreatedAt).endsWith("+09:00");
        assertThat(OffsetDateTime.parse(responseCreatedAt)).isEqualTo(toKst(createdAt));
    }

    @Test
    @DisplayName("size를 생략하면 기본 20개까지 반환하고 남은 게시글이 있으면 hasNext=true와 nextCursor를 반환한다.")
    void getFeed_withoutSize_returnsDefault20PostsAndNextCursor() throws Exception {
        // given
        LocalDateTime base = LocalDateTime.now().minusDays(1);
        Long twentiethPostId = null;
        for (int i = 0; i < 21; i++) {
            Long postId = insertPost(memberId, gangnamZoneId, base.plusMinutes(i));
            if (i == 1) {
                twentiethPostId = postId;
            }
        }

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(20))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.nextCursor").value(twentiethPostId));
    }

    @Test
    @DisplayName("cursor와 size를 전달하면 커서 이후의 게시글을 size개만큼 반환한다.")
    void getFeed_withCursorAndSize_returnsNextPage() throws Exception {
        // given
        insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(3));
        Long second = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(2));
        Long third = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .param("cursor", String.valueOf(third))
                        .param("size", "1")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(1))
                .andExpect(jsonPath("$.data.posts[0].postId").value(second))
                .andExpect(jsonPath("$.data.hasNext").value(true))
                .andExpect(jsonPath("$.data.nextCursor").value(second));
    }

    @Test
    @DisplayName("다른 Zone에서 피드를 조회하면 해당 Zone의 게시글만 반환한다.")
    void getFeed_otherZone_returnsOnlyCurrentZonePosts() throws Exception {
        // given
        insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(0))
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    @DisplayName("검색어와 인기순을 함께 전달하면 검색된 게시글을 좋아요 많은 순으로 반환한다.")
    void getFeed_withKeywordAndPopularSort_returnsMatchingPostsByLikes() throws Exception {
        // given
        Long liked = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(3));
        Long newer = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(2));
        Long other = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        jdbcTemplate.update("UPDATE post SET content = '산책로' WHERE post_id = ?", other);
        jdbcTemplate.update("INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, NOW())",
                liked, memberId);

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .param("keyword", "게시글")
                        .param("sort", "POPULAR")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(2))
                .andExpect(jsonPath("$.data.posts[0].postId").value(liked))
                .andExpect(jsonPath("$.data.posts[1].postId").value(newer));
    }

    @Test
    @DisplayName("지원하지 않는 정렬 기준을 전달하면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void getFeed_unknownSort_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .param("sort", "OLDEST")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("삭제된 게시글은 피드에 포함되지 않는다.")
    void getFeed_deletedPost_isExcluded() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        jdbcTemplate.update("UPDATE post SET status = 'DELETED' WHERE post_id = ?", postId);

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts.length()").value(0));
    }

    @Test
    @DisplayName("피드 게시글 작성자가 탈퇴했으면 '탈퇴한 회원' 닉네임과 기본 프로필 이미지를 반환한다.")
    void getFeed_inactiveAuthor_returnsWithdrawnNicknameAndDefaultProfileImage() throws Exception {
        // given
        Long authorId = insertMember("writer", gangnamZoneId);
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', profile_image_url = ? WHERE member_id = ?",
                validImageUrl("png"), authorId
        );
        insertPost(authorId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.posts[0].authorNickname").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.data.posts[0].authorProfileImageUrl").value("/images/default-profile.png"));
    }

    @Test
    @DisplayName("size가 허용 범위를 벗어나면 400 상태와 G_002 에러를 반환한다.")
    void getFeed_sizeOutOfRange_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .param("size", "51")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("cursor가 숫자가 아니면 400 상태와 G_002 에러를 반환한다.")
    void getFeed_nonNumericCursor_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .param("cursor", "abc")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 피드를 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getFeed_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 피드를 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getFeed_unauthenticated_returns401() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== GET /api/v1/posts/me =====================

    @Test
    @DisplayName("내가 쓴 글을 조회하면 200 OK와 본인 게시글만 반환하고 작성 좌표는 응답에 포함하지 않는다.")
    void getMyPosts_success_returnsOwnPostsWithoutCoordinates() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(2));
        insertPost(insertMember("member2", gangnamZoneId), gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.posts.length()").value(1))
                .andExpect(jsonPath("$.data.posts[0].postId").value(postId))
                .andExpect(jsonPath("$.data.posts[0].latitude").doesNotExist())
                .andExpect(jsonPath("$.data.posts[0].longitude").doesNotExist())
                .andExpect(jsonPath("$.data.hasNext").value(false));
    }

    @Test
    @DisplayName("위치 헤더 없이 내가 쓴 글을 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getMyPosts_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 내가 쓴 글을 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getMyPosts_unauthenticated_returns401() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/me")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== GET /api/v1/posts/{postId} =====================

    @Test
    @DisplayName("현재 Zone의 게시글을 조회하면 200 OK와 상세 정보를 반환하고 작성 좌표는 응답에 포함하지 않는다.")
    void getPost_sameZone_returnsDetailWithoutCoordinates() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        String imageUrl = validImageUrl("jpg");
        insertImage(postId, imageUrl, 0);

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.postId").value(postId))
                .andExpect(jsonPath("$.data.zoneName").value("강남구"))
                .andExpect(jsonPath("$.data.authorNickname").value("member1"))
                .andExpect(jsonPath("$.data.authorProfileImageUrl").value("/images/default-profile.png"))
                .andExpect(jsonPath("$.data.residentType").value("RESIDENT"))
                .andExpect(jsonPath("$.data.content").value("게시글 본문"))
                .andExpect(jsonPath("$.data.imageUrls.length()").value(1))
                .andExpect(jsonPath("$.data.imageUrls[0]").value(imageUrl))
                .andExpect(jsonPath("$.data.likeCount").value(0))
                .andExpect(jsonPath("$.data.liked").value(false))
                .andExpect(jsonPath("$.data.mine").value(true))
                .andExpect(jsonPath("$.data.edited").value(false))
                .andExpect(jsonPath("$.data.latitude").doesNotExist())
                .andExpect(jsonPath("$.data.longitude").doesNotExist());
    }

    @Test
    @DisplayName("게시글 작성 시각을 +09:00 오프셋 형식으로 반환한다.")
    void getPost_returnsCreatedAtWithKstOffset() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusHours(1);
        Long postId = insertPost(memberId, gangnamZoneId, createdAt);

        // when
        MvcResult result = mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andReturn();

        // then
        String responseCreatedAt = readJson(result).path("data").path("createdAt").asString();
        assertThat(responseCreatedAt).endsWith("+09:00");
        assertThat(OffsetDateTime.parse(responseCreatedAt)).isEqualTo(toKst(createdAt));
    }

    @Test
    @DisplayName("작성자가 탈퇴했으면 200 OK와 함께 '탈퇴한 회원' 닉네임과 기본 프로필 이미지를 반환한다.")
    void getPost_inactiveAuthor_returnsWithdrawnNicknameAndDefaultProfileImage() throws Exception {
        // given
        Long authorId = insertMember("writer", gangnamZoneId);
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', profile_image_url = ? WHERE member_id = ?",
                validImageUrl("png"), authorId
        );
        Long postId = insertPost(authorId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.authorNickname").value("탈퇴한 회원"))
                .andExpect(jsonPath("$.data.authorProfileImageUrl").value("/images/default-profile.png"))
                .andExpect(jsonPath("$.data.mine").value(false));
    }

    @Test
    @DisplayName("다른 Zone에서 게시글을 조회하면 403 상태와 P_005 에러를 반환한다.")
    void getPost_otherZone_returns403() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("삭제된 게시글을 조회하면 404 상태와 P_003 에러를 반환한다.")
    void getPost_deletedPost_returns404() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        jdbcTemplate.update("UPDATE post SET status = 'DELETED' WHERE post_id = ?", postId);

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 조회하면 404 상태와 P_003 에러를 반환한다.")
    void getPost_nonExistingPost_returns404() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", 999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 게시글을 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getPost_missingLocationHeader_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 게시글을 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getPost_unauthenticated_returns401() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== PATCH /api/v1/posts/{postId} =====================

    @Test
    @DisplayName("작성자가 같은 Zone에서 게시글을 수정하면 200 OK를 반환하고 본문·이미지가 교체되며 작성 위치와 resident_type은 유지된다.")
    void updatePost_ownerInSameZone_returnsOkAndPersistsChanges() throws Exception {
        // given
        LocalDateTime createdAt = LocalDateTime.now().truncatedTo(ChronoUnit.SECONDS).minusHours(1);
        Long postId = insertPost(memberId, gangnamZoneId, createdAt);
        insertImage(postId, validImageUrl("jpg"), 0);
        List<String> newImageUrls = List.of(validImageUrl("webp"), validImageUrl("png"));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", newImageUrls);

        // when
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                """
                SELECT content, zone_id, latitude, longitude, resident_type, created_at, updated_at
                FROM post WHERE post_id = ?
                """,
                postId
        );
        assertThat(savedPost.get("content")).isEqualTo("수정된 본문");
        assertThat(savedPost.get("zone_id")).isEqualTo(gangnamZoneId);
        assertThat(savedPost.get("latitude")).isEqualTo(37.4981);
        assertThat(savedPost.get("longitude")).isEqualTo(127.0285);
        assertThat(savedPost.get("resident_type")).isEqualTo("RESIDENT");
        assertThat(savedPost.get("created_at")).isEqualTo(createdAt);
        assertThat((LocalDateTime) savedPost.get("updated_at")).isAfter(createdAt);
        List<String> savedUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM post_image WHERE post_id = ? ORDER BY display_order", String.class, postId);
        assertThat(savedUrls).containsExactlyElementsOf(newImageUrls);
    }

    @Test
    @DisplayName("게시글을 수정한 뒤 상세 조회하면 수정된 본문과 이미지, edited=true를 반환한다.")
    void updatePost_thenGetPost_returnsUpdatedDetail() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        String imageUrl = validImageUrl("png");
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of(imageUrl));
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isOk());

        // when & then
        mockMvc.perform(get("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.content").value("수정된 본문"))
                .andExpect(jsonPath("$.data.imageUrls[0]").value(imageUrl))
                .andExpect(jsonPath("$.data.edited").value(true));
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 수정하면 403 상태와 P_004 에러를 반환한다.")
    void updatePost_notOwner_returns403() throws Exception {
        // given
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long postId = insertPost(otherMemberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_POST_OWNER.getCode()));
    }

    @Test
    @DisplayName("다른 Zone에서 게시글을 수정하면 403 상태와 P_005 에러를 반환한다.")
    void updatePost_otherZone_returns403() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("본문이 공백뿐이면 400 상태와 P_001 에러를 반환한다.")
    void updatePost_blankContent_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("   ", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.INVALID_CONTENT.getCode()));
    }

    @Test
    @DisplayName("이미지가 6장이면 400 상태와 P_002 에러를 반환한다.")
    void updatePost_sixImages_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        List<String> sixImages = List.of(
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg"),
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg")
        );
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", sixImages);

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.INVALID_IMAGE_COUNT.getCode()));
    }

    @Test
    @DisplayName("서비스 저장소가 아닌 이미지 URL이면 400 상태와 I_005 에러를 반환한다.")
    void updatePost_externalImageUrl_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of("https://evil.example.com/a.jpg"));

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.INVALID_IMAGE_URL.getCode()));
    }

    @Test
    @DisplayName("삭제된 게시글을 수정하면 404 상태와 P_003 에러를 반환한다.")
    void updatePost_deletedPost_returns404() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        jdbcTemplate.update("UPDATE post SET status = 'DELETED' WHERE post_id = ?", postId);
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 게시글을 수정하면 400 상태와 Z_001 에러를 반환한다.")
    void updatePost_missingLocationHeader_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 게시글을 수정하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void updatePost_unauthenticated_returns401() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        PostUpdateRequest request = new PostUpdateRequest("수정된 본문", List.of());

        // when & then
        mockMvc.perform(patch("/api/v1/posts/{postId}", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(toJson(request)))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== DELETE /api/v1/posts/{postId} =====================

    @Test
    @DisplayName("작성자가 같은 Zone에서 게시글을 삭제하면 200 OK를 반환하고 게시글과 댓글이 DELETED로 변경된다.")
    void deletePost_ownerInSameZone_returns200AndDeletesPostAndComments() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        Long commentId = insertComment(postId);

        // when
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"));

        // then
        String postStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM post WHERE post_id = ?", String.class, postId);
        String commentStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM comment WHERE comment_id = ?", String.class, commentId);
        assertThat(postStatus).isEqualTo("DELETED");
        assertThat(commentStatus).isEqualTo("DELETED");
    }

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 삭제하면 403 상태와 P_004 에러를 반환한다.")
    void deletePost_notOwner_returns403() throws Exception {
        // given
        Long otherMemberId = insertMember("member2", gangnamZoneId);
        Long postId = insertPost(otherMemberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_POST_OWNER.getCode()));
    }

    @Test
    @DisplayName("다른 Zone에서 게시글을 삭제하면 403 상태와 P_005 에러를 반환한다.")
    void deletePost_otherZone_returns403() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", MAPO_LAT)
                        .header("X-Longitude", MAPO_LNG))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.ZONE_MISMATCH.getCode()));
    }

    @Test
    @DisplayName("이미 삭제된 게시글을 삭제하면 404 상태와 P_003 에러를 반환한다.")
    void deletePost_deletedPost_returns404() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));
        jdbcTemplate.update("UPDATE post SET status = 'DELETED' WHERE post_id = ?", postId);

        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 삭제하면 404 상태와 P_003 에러를 반환한다.")
    void deletePost_nonExistingPost_returns404() throws Exception {
        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", 999L)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(PostError.NOT_FOUND.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 게시글을 삭제하면 400 상태와 Z_001 에러를 반환한다.")
    void deletePost_missingLocationHeader_returns400() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 게시글을 삭제하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void deletePost_unauthenticated_returns401() throws Exception {
        // given
        Long postId = insertPost(memberId, gangnamZoneId, LocalDateTime.now().minusHours(1));

        // when & then
        mockMvc.perform(delete("/api/v1/posts/{postId}", postId)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== 테스트 헬퍼 =====================

    private String toJson(Object value) {
        return objectMapper.writeValueAsString(value);
    }

    private JsonNode readJson(MvcResult result) throws Exception {
        return objectMapper.readTree(result.getResponse().getContentAsString());
    }

    private OffsetDateTime toKst(LocalDateTime dateTime) {
        return dateTime.atZone(ZoneId.of("Asia/Seoul")).toOffsetDateTime();
    }

    private String validImageUrl(String extension) {
        return storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/"
                + UUID.randomUUID() + "." + extension;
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

    private Long insertPost(Long writerId, Long zoneId, LocalDateTime createdAt) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", 37.4981, 127.0285, "ACTIVE", createdAt, createdAt
        );
    }

    private void insertImage(Long postId, String imageUrl, int displayOrder) {
        jdbcTemplate.update(
                "INSERT INTO post_image (post_id, image_url, display_order) VALUES (?, ?, ?)",
                postId, imageUrl, displayOrder
        );
    }

    private Long insertComment(Long postId) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'RESIDENT', NULL, ?, ?, ?, ?)
                """,
                postId, memberId, "댓글 본문", "ACTIVE", now, now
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