package com.momentseoul.momentseoul.post.controller;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.post.controller.dto.request.PostCreateRequest;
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
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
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