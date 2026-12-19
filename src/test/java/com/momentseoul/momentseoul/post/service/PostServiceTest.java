package com.momentseoul.momentseoul.post.service;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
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
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

@ServiceTest
@RequiredArgsConstructor
class PostServiceTest {

    // FixedClockTestConfiguration 기준 현재 시각: 2026-12-12 09:00 (KST)
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);
    private static final double LATITUDE = 37.4979;
    private static final double LONGITUDE = 127.0276;

    private final PostService postService;
    private final JdbcTemplate jdbcTemplate;
    private final StorageProperties storageProperties;

    private Long zoneId;
    private Long otherZoneId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        otherZoneId = insertZone("마포구");
        memberId = insertMember("member1", zoneId, "ACTIVE");
    }

    // ===================== checkAvailability =====================

    @Test
    @DisplayName("같은 Zone에 작성한 글이 없으면 작성 가능 상태를 반환한다.")
    void checkAvailability_noPost_returnsAvailable() {
        // given (작성한 글 없음)

        // when
        PostAvailabilityResponse response = postService.checkAvailability(memberId, zoneId);

        // then
        assertThat(response.available()).isTrue();
        assertThat(response.availableAt()).isNull();
    }

    @Test
    @DisplayName("같은 Zone에 23시간 전 작성한 글이 있으면 작성 불가 상태와 작성 가능 시각을 반환한다.")
    void checkAvailability_postWithin24Hours_returnsUnavailableWithAvailableAt() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(23));

        // when
        PostAvailabilityResponse response = postService.checkAvailability(memberId, zoneId);

        // then
        assertThat(response.available()).isFalse();
        assertThat(response.availableAt())
                .isEqualTo(OffsetDateTime.of(NOW.plusHours(1), ZoneOffset.ofHours(9)));
    }

    @Test
    @DisplayName("같은 Zone의 마지막 글 작성 후 정확히 24시간이 지나면 작성 가능 상태를 반환한다.")
    void checkAvailability_exactly24HoursPassed_returnsAvailable() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(24));

        // when
        PostAvailabilityResponse response = postService.checkAvailability(memberId, zoneId);

        // then
        assertThat(response.available()).isTrue();
    }

    // ===================== createPost - 성공 =====================

    @Test
    @DisplayName("등록 동네에서 이미지와 함께 글을 작성하면 RESIDENT로 저장되고 이미지가 순서대로 저장된다.")
    void createPost_inRegisteredZoneWithImages_savesPostAsResidentAndImagesInOrder() {
        // given
        List<String> imageUrls = List.of(validImageUrl("jpg"), validImageUrl("png"));

        // when
        Long postId = postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", imageUrls);

        // then
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                "SELECT member_id, zone_id, resident_type, content, latitude, longitude, status FROM post WHERE post_id = ?",
                postId
        );
        assertThat(savedPost.get("member_id")).isEqualTo(memberId);
        assertThat(savedPost.get("zone_id")).isEqualTo(zoneId);
        assertThat(savedPost.get("resident_type")).isEqualTo("RESIDENT");
        assertThat(savedPost.get("content")).isEqualTo("본문");
        assertThat(savedPost.get("latitude")).isEqualTo(LATITUDE);
        assertThat(savedPost.get("longitude")).isEqualTo(LONGITUDE);
        assertThat(savedPost.get("status")).isEqualTo("ACTIVE");

        List<String> savedUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM post_image WHERE post_id = ? ORDER BY display_order",
                String.class, postId
        );
        assertThat(savedUrls).containsExactlyElementsOf(imageUrls);
    }

    @Test
    @DisplayName("등록 동네가 아닌 Zone에서 글을 작성하면 VISITOR로 저장된다.")
    void createPost_inOtherZone_savesPostAsVisitor() {
        // when
        Long postId = postService.createPost(memberId, otherZoneId, LATITUDE, LONGITUDE, "본문", List.of());

        // then
        assertThat(findResidentType(postId)).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("등록 동네가 없는 회원이 글을 작성하면 VISITOR로 저장된다.")
    void createPost_memberWithoutZone_savesPostAsVisitor() {
        // given
        Long nonResidentId = insertMember("member2", null, "ACTIVE");

        // when
        Long postId = postService.createPost(nonResidentId, zoneId, LATITUDE, LONGITUDE, "본문", List.of());

        // then
        assertThat(findResidentType(postId)).isEqualTo("VISITOR");
    }

    @Test
    @DisplayName("이미지 목록이 null이면 이미지 없이 글이 저장된다.")
    void createPost_nullImageUrls_savesPostWithoutImages() {
        // when
        Long postId = postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", null);

        // then
        Long imageCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_image WHERE post_id = ?", Long.class, postId);
        assertThat(postId).isNotNull();
        assertThat(imageCount).isZero();
    }

    @Test
    @DisplayName("다른 Zone에 24시간 이내 작성한 글이 있어도 현재 Zone에는 글을 작성할 수 있다.")
    void createPost_recentPostInOtherZone_succeeds() {
        // given
        insertPost(memberId, otherZoneId, "ACTIVE", NOW.minusHours(1));

        // when
        Long postId = postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", List.of());

        // then
        assertThat(postId).isNotNull();
    }

    // ===================== createPost - 실패 =====================

    @Test
    @DisplayName("같은 Zone에 24시간 이내 작성한 글이 있으면 작성 가능 시각과 함께 WRITE_COOLDOWN 예외가 발생한다.")
    void createPost_within24Hours_throwsWriteCooldownWithAvailableAt() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(23));
        OffsetDateTime expectedAvailableAt = OffsetDateTime.of(NOW.plusHours(1), ZoneOffset.ofHours(9));

        // when & then
        assertThatThrownBy(() -> postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", List.of()))
                .isInstanceOf(CoreException.class)
                .satisfies(e -> {
                    CoreException exception = (CoreException) e;
                    assertThat(exception.getErrorCode()).isEqualTo(PostError.WRITE_COOLDOWN);
                    assertThat(exception.getData()).isEqualTo(Map.of("availableAt", expectedAvailableAt));
                });
    }

    @Test
    @DisplayName("본문이 공백뿐이면 INVALID_CONTENT 예외가 발생한다.")
    void createPost_blankContent_throwsInvalidContent() {
        // when & then
        assertThatThrownBy(() -> postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "   ", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_CONTENT);
    }

    @Test
    @DisplayName("이미지가 6장이면 INVALID_IMAGE_COUNT 예외가 발생한다.")
    void createPost_sixImages_throwsInvalidImageCount() {
        // given
        List<String> imageUrls = List.of(
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg"),
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg")
        );

        // when & then
        assertThatThrownBy(() -> postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", imageUrls))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_IMAGE_COUNT);
    }

    @Test
    @DisplayName("서비스 저장소가 아닌 외부 이미지 URL이면 INVALID_IMAGE_URL 예외가 발생한다.")
    void createPost_externalImageUrl_throwsInvalidImageUrl() {
        // given
        List<String> imageUrls = List.of("https://evil.example.com/image.jpg");

        // when & then
        assertThatThrownBy(() -> postService.createPost(memberId, zoneId, LATITUDE, LONGITUDE, "본문", imageUrls))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("존재하지 않는 회원이 글을 작성하면 NOT_FOUND 예외가 발생한다.")
    void createPost_nonExistingMember_throwsMemberNotFound() {
        // when & then
        assertThatThrownBy(() -> postService.createPost(999L, zoneId, LATITUDE, LONGITUDE, "본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 글을 작성하면 INACTIVE_MEMBER 예외가 발생한다.")
    void createPost_inactiveMember_throwsInactiveMember() {
        // given
        Long inactiveMemberId = insertMember("member2", zoneId, "INACTIVE");

        // when & then
        assertThatThrownBy(() -> postService.createPost(inactiveMemberId, zoneId, LATITUDE, LONGITUDE, "본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    // ===================== 테스트 데이터 헬퍼 =====================

    private String validImageUrl(String extension) {
        return storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/"
                + UUID.randomUUID() + "." + extension;
    }

    private String findResidentType(Long postId) {
        return jdbcTemplate.queryForObject(
                "SELECT resident_type FROM post WHERE post_id = ?", String.class, postId);
    }

    private Long insertZone(String zoneName) {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName,
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMember(String nickname, Long zoneId, String status) {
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

    private Long insertPost(Long writerId, Long zoneId, String status, LocalDateTime createdAt) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", LATITUDE, LONGITUDE, status, createdAt, createdAt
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