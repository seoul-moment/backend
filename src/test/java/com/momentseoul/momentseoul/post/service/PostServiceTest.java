package com.momentseoul.momentseoul.post.service;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostDetailResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedItemResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedResponse;
import com.momentseoul.momentseoul.post.domain.PostSort;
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

    // ===================== getFeed - 성공 =====================

    @Test
    @DisplayName("게시글 수가 size보다 적으면 최신순 목록과 hasNext=false, nextCursor=null을 반환한다.")
    void getFeed_postsWithinSize_returnsLastPage() {
        // given
        Long first = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        Long second = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(second, first);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    @DisplayName("게시글 수가 size와 같으면 hasNext=false, nextCursor=null을 반환한다.")
    void getFeed_postsEqualToSize_returnsHasNextFalse() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 2);

        // then
        assertThat(response.posts()).hasSize(2);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    @DisplayName("게시글 수가 size보다 많으면 size개만 반환하고 hasNext=true와 마지막 게시글 ID를 nextCursor로 반환한다.")
    void getFeed_morePostsThanSize_returnsHasNextAndNextCursor() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(3));
        Long second = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        Long third = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 2);

        // then
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(third, second);
        assertThat(response.hasNext()).isTrue();
        assertThat(response.nextCursor()).isEqualTo(second);
    }

    @Test
    @DisplayName("nextCursor로 다음 페이지를 조회하면 이전 페이지 이후의 게시글을 반환한다.")
    void getFeed_withNextCursor_returnsNextPage() {
        // given
        Long first = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(3));
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long nextCursor = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 2).nextCursor();

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, nextCursor, 2);

        // then
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(first);
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    @DisplayName("다른 Zone의 글과 삭제된 글은 피드에 포함되지 않는다.")
    void getFeed_otherZoneAndDeletedPosts_areExcluded() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(3));
        insertPost(memberId, zoneId, "DELETED", NOW.minusHours(2));
        insertPost(memberId, otherZoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(postId);
    }

    @Test
    @DisplayName("피드 게시글에 작성자·대표 이미지·이미지 수·좋아요·댓글 수와 KST 작성 일시를 담아 반환한다.")
    void getFeed_postWithImagesLikesComments_returnsItemFields() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        String firstImageUrl = validImageUrl("jpg");
        insertImage(postId, validImageUrl("png"), 1);
        insertImage(postId, firstImageUrl, 0);
        insertLike(postId, memberId);
        Long commentId = insertComment(postId, null);
        insertComment(postId, commentId);

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).singleElement().satisfies(item -> {
            assertThat(item.postId()).isEqualTo(postId);
            assertThat(item.authorNickname()).isEqualTo("member1");
            assertThat(item.authorProfileImageUrl()).isEqualTo("/images/default-profile.png");
            assertThat(item.residentType()).isEqualTo(ResidentType.RESIDENT);
            assertThat(item.content()).isEqualTo("게시글 본문");
            assertThat(item.thumbnailUrl()).isEqualTo(firstImageUrl);
            assertThat(item.imageCount()).isEqualTo(2);
            assertThat(item.likeCount()).isEqualTo(1);
            assertThat(item.liked()).isTrue();
            assertThat(item.commentCount()).isEqualTo(2);
            assertThat(item.createdAt()).isEqualTo(OffsetDateTime.of(NOW.minusHours(1), ZoneOffset.ofHours(9)));
        });
    }

    @Test
    @DisplayName("이미지·좋아요·댓글이 없으면 대표 이미지는 null, 집계값은 0, liked는 false를 반환한다.")
    void getFeed_postWithoutImagesLikesComments_returnsNullThumbnailAndZeroCounts() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).singleElement().satisfies(item -> {
            assertThat(item.thumbnailUrl()).isNull();
            assertThat(item.imageCount()).isZero();
            assertThat(item.likeCount()).isZero();
            assertThat(item.liked()).isFalse();
            assertThat(item.commentCount()).isZero();
        });
    }

    @Test
    @DisplayName("다른 회원만 좋아요한 게시글이면 좋아요 수와 liked=false를 반환한다.")
    void getFeed_likedOnlyByOthers_returnsLikeCountAndLikedFalse() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        insertLike(postId, otherMemberId);

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).singleElement().satisfies(item -> {
            assertThat(item.likeCount()).isEqualTo(1);
            assertThat(item.liked()).isFalse();
        });
    }

    @Test
    @DisplayName("작성자가 탈퇴했으면 '탈퇴한 회원' 닉네임과 기본 프로필 이미지를 반환한다.")
    void getFeed_inactiveAuthor_returnsWithdrawnNicknameAndDefaultProfileImage() {
        // given
        Long authorId = insertMember("writer", zoneId, "INACTIVE");
        updateProfileImage(authorId, validImageUrl("png"));
        insertPost(authorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).singleElement().satisfies(item -> {
            assertThat(item.authorNickname()).isEqualTo("탈퇴한 회원");
            assertThat(item.authorProfileImageUrl()).isEqualTo("/images/default-profile.png");
        });
    }

    @Test
    @DisplayName("현재 Zone에 게시글이 없으면 빈 목록과 hasNext=false를 반환한다.")
    void getFeed_noPost_returnsEmptyPosts() {
        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).isEmpty();
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    @DisplayName("size가 최댓값 50이면 정상 조회된다.")
    void getFeed_maxSize_returnsPosts() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 50);

        // then
        assertThat(response.posts()).hasSize(1);
    }

    @Test
    @DisplayName("검색어의 앞뒤 공백을 제거하고 본문에 검색어가 있는 게시글만 반환한다.")
    void getFeed_withKeyword_returnsMatchingPosts() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        jdbcTemplate.update("UPDATE post SET content = '조용한 카페 발견' WHERE post_id = ?", postId);
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, " 카페 ", PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(postId);
    }

    @Test
    @DisplayName("검색어가 공백뿐이면 전체 게시글을 반환한다.")
    void getFeed_blankKeyword_returnsAllPosts() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, "  ", PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).hasSize(1);
    }

    @Test
    @DisplayName("이모지를 포함한 검색어가 정확히 50자이면 정상 조회된다.")
    void getFeed_maxLengthKeyword_returnsPosts() {
        // given
        String keyword = "🍀".repeat(50);

        // when
        PostFeedResponse response = postService.getFeed(memberId, zoneId, keyword, PostSort.LATEST, null, 20);

        // then
        assertThat(response.posts()).isEmpty();
    }

    @Test
    @DisplayName("인기순으로 nextCursor를 따라가면 모든 게시글을 좋아요 많은 순으로 한 번씩 반환한다.")
    void getFeed_popularWithNextCursor_returnsEachPostOnce() {
        // given
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        Long mostLiked = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(4));
        Long noLike = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(3));
        Long olderOneLike = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(2));
        Long newerOneLike = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertLike(mostLiked, memberId);
        insertLike(mostLiked, otherMemberId);
        insertLike(olderOneLike, memberId);
        insertLike(newerOneLike, memberId);

        // when
        PostFeedResponse firstPage = postService.getFeed(memberId, zoneId, null, PostSort.POPULAR, null, 2);
        PostFeedResponse secondPage = postService.getFeed(
                memberId, zoneId, null, PostSort.POPULAR, firstPage.nextCursor(), 2);

        // then
        assertThat(firstPage.posts()).extracting(PostFeedItemResponse::postId)
                .containsExactly(mostLiked, newerOneLike);
        assertThat(secondPage.posts()).extracting(PostFeedItemResponse::postId)
                .containsExactly(olderOneLike, noLike);
        assertThat(secondPage.hasNext()).isFalse();
    }

    // ===================== getFeed - 실패 =====================

    @Test
    @DisplayName("검색어가 50자를 초과하면 INVALID_REQUEST 예외가 발생한다.")
    void getFeed_keywordOverMax_throwsInvalidRequest() {
        // given
        String keyword = "가".repeat(51);

        // when & then
        assertThatThrownBy(() -> postService.getFeed(memberId, zoneId, keyword, PostSort.LATEST, null, 20))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.INVALID_REQUEST);
    }

    @Test
    @DisplayName("size가 0이면 INVALID_REQUEST 예외가 발생한다.")
    void getFeed_zeroSize_throwsInvalidRequest() {
        // when & then
        assertThatThrownBy(() -> postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 0))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.INVALID_REQUEST);
    }

    @Test
    @DisplayName("size가 50을 초과하면 INVALID_REQUEST 예외가 발생한다.")
    void getFeed_sizeOverMax_throwsInvalidRequest() {
        // when & then
        assertThatThrownBy(() -> postService.getFeed(memberId, zoneId, null, PostSort.LATEST, null, 51))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.INVALID_REQUEST);
    }

    // ===================== getMyPosts =====================

    @Test
    @DisplayName("내가 쓴 글을 조회하면 현재 Zone에 본인이 쓴 글만 반환한다.")
    void getMyPosts_mixedPosts_returnsOnlyOwnPostsInZone() {
        // given
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(4));
        insertPost(memberId, zoneId, "DELETED", NOW.minusHours(3));
        insertPost(memberId, otherZoneId, "ACTIVE", NOW.minusHours(2));
        insertPost(otherMemberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostFeedResponse response = postService.getMyPosts(memberId, zoneId, null, 20);

        // then
        assertThat(response.posts()).singleElement().satisfies(item -> {
            assertThat(item.postId()).isEqualTo(postId);
            assertThat(item.authorNickname()).isEqualTo("member1");
        });
        assertThat(response.hasNext()).isFalse();
        assertThat(response.nextCursor()).isNull();
    }

    @Test
    @DisplayName("nextCursor로 다음 페이지를 조회하면 이전 페이지 이후의 내 글을 반환한다.")
    void getMyPosts_withNextCursor_returnsNextPage() {
        // given
        Long first = insertPost(memberId, zoneId, "ACTIVE", NOW.minusDays(3));
        Long second = insertPost(memberId, zoneId, "ACTIVE", NOW.minusDays(2));
        insertPost(memberId, zoneId, "ACTIVE", NOW.minusDays(1));
        Long nextCursor = postService.getMyPosts(memberId, zoneId, null, 2).nextCursor();

        // when
        PostFeedResponse response = postService.getMyPosts(memberId, zoneId, nextCursor, 2);

        // then
        assertThat(nextCursor).isEqualTo(second);
        assertThat(response.posts()).extracting(PostFeedItemResponse::postId).containsExactly(first);
        assertThat(response.hasNext()).isFalse();
    }

    @Test
    @DisplayName("내가 쓴 글의 size가 50을 초과하면 INVALID_REQUEST 예외가 발생한다.")
    void getMyPosts_sizeOverMax_throwsInvalidRequest() {
        // when & then
        assertThatThrownBy(() -> postService.getMyPosts(memberId, zoneId, null, 51))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.INVALID_REQUEST);
    }

    // ===================== getPost - 성공 =====================

    @Test
    @DisplayName("현재 Zone의 게시글을 조회하면 본문·작성자·이미지·작성 시각(+09:00)을 반환한다.")
    void getPost_sameZone_returnsDetail() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertImage(postId, "https://storage.test/bucket/b.png", 1);
        insertImage(postId, "https://storage.test/bucket/a.jpg", 0);

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.postId()).isEqualTo(postId);
        assertThat(response.content()).isEqualTo("게시글 본문");
        assertThat(response.authorNickname()).isEqualTo("member1");
        assertThat(response.imageUrls()).containsExactly(
                "https://storage.test/bucket/a.jpg",
                "https://storage.test/bucket/b.png"
        );
        assertThat(response.createdAt())
                .isEqualTo(OffsetDateTime.of(NOW.minusHours(1), ZoneOffset.ofHours(9)));
    }

    @Test
    @DisplayName("작성자가 탈퇴했으면 작성자 닉네임을 '탈퇴한 회원'으로 반환한다.")
    void getPost_inactiveAuthor_returnsWithdrawnNickname() {
        // given
        Long withdrawnAuthorId = insertMember("member2", zoneId, "INACTIVE");
        Long postId = insertPost(withdrawnAuthorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.authorNickname()).isEqualTo("탈퇴한 회원");
    }

    @Test
    @DisplayName("다른 회원의 글을 조회하면 요청자가 아닌 작성자의 닉네임을 반환한다.")
    void getPost_otherMembersPost_returnsAuthorNickname() {
        // given
        Long authorId = insertMember("writer", zoneId, "ACTIVE");
        Long postId = insertPost(authorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.authorNickname()).isEqualTo("writer");
    }

    @Test
    @DisplayName("게시글을 조회하면 현재 Zone 이름을 함께 반환한다.")
    void getPost_returnsZoneName() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.zoneName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("활성 작성자의 프로필 이미지를 변경했으면 변경된 프로필 이미지 URL을 반환한다.")
    void getPost_activeAuthor_returnsStoredProfileImage() {
        // given
        Long authorId = insertMember("writer", zoneId, "ACTIVE");
        updateProfileImage(authorId, "https://storage.test/bucket/profile.png");
        Long postId = insertPost(authorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.authorProfileImageUrl()).isEqualTo("https://storage.test/bucket/profile.png");
    }

    @Test
    @DisplayName("작성자가 탈퇴했으면 저장된 프로필 이미지 대신 기본 프로필 이미지를 반환한다.")
    void getPost_inactiveAuthor_returnsDefaultProfileImage() {
        // given
        Long withdrawnAuthorId = insertMember("member2", zoneId, "INACTIVE");
        updateProfileImage(withdrawnAuthorId, "https://storage.test/bucket/profile.png");
        Long postId = insertPost(withdrawnAuthorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.authorProfileImageUrl()).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("작성 후 작성자의 등록 동네가 바뀌어도 작성 시점에 저장된 residentType을 반환한다.")
    void getPost_authorChangedZone_returnsSnapshotResidentType() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1)); // resident_type = RESIDENT
        jdbcTemplate.update("UPDATE member SET zone_id = ? WHERE member_id = ?", otherZoneId, memberId);

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.residentType()).isEqualTo(ResidentType.RESIDENT);
    }

    @Test
    @DisplayName("좋아요한 게시글을 조회하면 좋아요 수와 liked=true를 반환한다.")
    void getPost_likedByRequester_returnsLikeCountAndLikedTrue() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        insertLike(postId, memberId);
        insertLike(postId, otherMemberId);

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.likeCount()).isEqualTo(2);
        assertThat(response.liked()).isTrue();
    }

    @Test
    @DisplayName("좋아요하지 않은 게시글을 조회하면 liked=false를 반환한다.")
    void getPost_notLikedByRequester_returnsLikedFalse() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        insertLike(postId, otherMemberId);

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.likeCount()).isEqualTo(1);
        assertThat(response.liked()).isFalse();
    }

    @Test
    @DisplayName("본인 글을 조회하면 mine=true를 반환한다.")
    void getPost_ownPost_returnsMineTrue() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.mine()).isTrue();
    }

    @Test
    @DisplayName("다른 회원의 글을 조회하면 mine=false를 반환한다.")
    void getPost_otherMembersPost_returnsMineFalse() {
        // given
        Long authorId = insertMember("member2", zoneId, "ACTIVE");
        Long postId = insertPost(authorId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.mine()).isFalse();
    }

    @Test
    @DisplayName("수정 이력이 없는 글은 edited=false를 반환한다.")
    void getPost_notEdited_returnsEditedFalse() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.edited()).isFalse();
    }

    @Test
    @DisplayName("updated_at이 created_at과 다르면 edited=true를 반환한다.")
    void getPost_edited_returnsEditedTrue() {
        // given
        Long postId = insertPostWithUpdatedAt(memberId, zoneId, NOW.minusHours(2), NOW.minusHours(1));

        // when
        PostDetailResponse response = postService.getPost(memberId, zoneId, "강남구", postId);

        // then
        assertThat(response.edited()).isTrue();
    }

    // ===================== getPost - 실패 =====================

    @Test
    @DisplayName("다른 Zone의 게시글을 조회하면 ZONE_MISMATCH 예외가 발생한다.")
    void getPost_otherZone_throwsZoneMismatch() {
        // given
        Long postId = insertPost(memberId, otherZoneId, "ACTIVE", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.getPost(memberId, zoneId, "강남구", postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
    }

    @Test
    @DisplayName("삭제된 게시글을 조회하면 NOT_FOUND 예외가 발생한다.")
    void getPost_deletedPost_throwsNotFound() {
        // given
        Long postId = insertPost(memberId, zoneId, "DELETED", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.getPost(memberId, zoneId, "강남구", postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("다른 Zone의 삭제된 게시글을 조회하면 ZONE_MISMATCH가 아닌 NOT_FOUND 예외가 발생한다.")
    void getPost_deletedPostInOtherZone_throwsNotFound() {
        // given
        Long postId = insertPost(memberId, otherZoneId, "DELETED", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.getPost(memberId, zoneId, "강남구", postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 조회하면 NOT_FOUND 예외가 발생한다.")
    void getPost_nonExistingPost_throwsNotFound() {
        // when & then
        assertThatThrownBy(() -> postService.getPost(memberId, zoneId, "강남구", 999L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== updatePost - 성공 =====================

    @Test
    @DisplayName("작성자가 같은 Zone에서 게시글을 수정하면 본문과 수정 일시가 갱신되고 이미지 목록이 요청 순서대로 교체된다.")
    void updatePost_ownerInSameZone_updatesContentAndReplacesImages() {
        // given
        LocalDateTime createdAt = NOW.minusHours(1);
        Long postId = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        insertImage(postId, validImageUrl("jpg"), 0);
        insertImage(postId, validImageUrl("png"), 1);
        List<String> newImageUrls = List.of(validImageUrl("webp"), validImageUrl("jpg"), validImageUrl("png"));

        // when
        postService.updatePost(memberId, zoneId, postId, "수정된 본문", newImageUrls);

        // then
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                "SELECT content, created_at, updated_at FROM post WHERE post_id = ?", postId);
        assertThat(savedPost.get("content")).isEqualTo("수정된 본문");
        assertThat(savedPost.get("created_at")).isEqualTo(createdAt);
        assertThat((LocalDateTime) savedPost.get("updated_at")).isAfter(createdAt);
        assertThat(findImageUrls(postId)).containsExactlyElementsOf(newImageUrls);
    }

    @Test
    @DisplayName("게시글을 수정해도 작성 위치(좌표, Zone)와 resident_type은 변경되지 않는다.")
    void updatePost_ownerInSameZone_keepsLocationAndResidentType() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        jdbcTemplate.update("UPDATE member SET zone_id = ? WHERE member_id = ?", otherZoneId, memberId);

        // when
        postService.updatePost(memberId, zoneId, postId, "수정된 본문", List.of());

        // then
        Map<String, Object> savedPost = jdbcTemplate.queryForMap(
                "SELECT zone_id, latitude, longitude, resident_type, status FROM post WHERE post_id = ?", postId);
        assertThat(savedPost.get("zone_id")).isEqualTo(zoneId);
        assertThat(savedPost.get("latitude")).isEqualTo(LATITUDE);
        assertThat(savedPost.get("longitude")).isEqualTo(LONGITUDE);
        assertThat(savedPost.get("resident_type")).isEqualTo("RESIDENT");
        assertThat(savedPost.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("이미지 목록을 비워서 수정하면 기존 이미지가 모두 삭제된다.")
    void updatePost_emptyImageUrls_removesAllImages() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertImage(postId, validImageUrl("jpg"), 0);

        // when
        postService.updatePost(memberId, zoneId, postId, "수정된 본문", List.of());

        // then
        assertThat(findImageUrls(postId)).isEmpty();
    }

    @Test
    @DisplayName("이미지 목록이 null이면 빈 목록으로 간주해 기존 이미지가 모두 삭제된다.")
    void updatePost_nullImageUrls_removesAllImages() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertImage(postId, validImageUrl("jpg"), 0);

        // when
        postService.updatePost(memberId, zoneId, postId, "수정된 본문", null);

        // then
        assertThat(findImageUrls(postId)).isEmpty();
    }

    @Test
    @DisplayName("기존 이미지 URL의 순서를 바꿔 수정하면 바뀐 순서대로 저장된다.")
    void updatePost_reorderedExistingImages_savesInNewOrder() {
        // given
        String first = validImageUrl("jpg");
        String second = validImageUrl("png");
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertImage(postId, first, 0);
        insertImage(postId, second, 1);

        // when
        postService.updatePost(memberId, zoneId, postId, "게시글 본문", List.of(second, first));

        // then
        assertThat(findImageUrls(postId)).containsExactly(second, first);
    }

    // ===================== updatePost - 실패 =====================

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 수정하면 NOT_POST_OWNER 예외가 발생하고 게시글과 이미지는 유지된다.")
    void updatePost_notOwner_throwsNotPostOwnerAndKeepsData() {
        // given
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        String imageUrl = validImageUrl("jpg");
        insertImage(postId, imageUrl, 0);

        // when & then
        assertThatThrownBy(() -> postService.updatePost(otherMemberId, zoneId, postId, "수정된 본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_POST_OWNER);
        assertThat(findPostContent(postId)).isEqualTo("게시글 본문");
        assertThat(findImageUrls(postId)).containsExactly(imageUrl);
    }

    @Test
    @DisplayName("다른 Zone에서 게시글을 수정하면 ZONE_MISMATCH 예외가 발생하고 게시글은 유지된다.")
    void updatePost_otherZone_throwsZoneMismatchAndKeepsData() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.updatePost(memberId, otherZoneId, postId, "수정된 본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(findPostContent(postId)).isEqualTo("게시글 본문");
    }

    @Test
    @DisplayName("본문이 공백뿐이면 INVALID_CONTENT 예외가 발생하고 게시글은 유지된다.")
    void updatePost_blankContent_throwsInvalidContent() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.updatePost(memberId, zoneId, postId, "   ", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_CONTENT);
        assertThat(findPostContent(postId)).isEqualTo("게시글 본문");
    }

    @Test
    @DisplayName("이미지가 6장이면 INVALID_IMAGE_COUNT 예외가 발생하고 기존 이미지는 유지된다.")
    void updatePost_sixImages_throwsInvalidImageCount() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        String imageUrl = validImageUrl("jpg");
        insertImage(postId, imageUrl, 0);
        List<String> sixImages = List.of(
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg"),
                validImageUrl("jpg"), validImageUrl("jpg"), validImageUrl("jpg")
        );

        // when & then
        assertThatThrownBy(() -> postService.updatePost(memberId, zoneId, postId, "수정된 본문", sixImages))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_IMAGE_COUNT);
        assertThat(findImageUrls(postId)).containsExactly(imageUrl);
    }

    @Test
    @DisplayName("서비스 저장소가 아닌 외부 이미지 URL이면 INVALID_IMAGE_URL 예외가 발생하고 기존 이미지는 유지된다.")
    void updatePost_externalImageUrl_throwsInvalidImageUrl() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        String imageUrl = validImageUrl("jpg");
        insertImage(postId, imageUrl, 0);

        // when & then
        assertThatThrownBy(() -> postService.updatePost(
                memberId, zoneId, postId, "수정된 본문", List.of("https://evil.example.com/a.jpg")))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
        assertThat(findImageUrls(postId)).containsExactly(imageUrl);
    }

    @Test
    @DisplayName("삭제된 게시글을 수정하면 NOT_FOUND 예외가 발생한다.")
    void updatePost_deletedPost_throwsNotFound() {
        // given
        Long postId = insertPost(memberId, zoneId, "DELETED", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.updatePost(memberId, zoneId, postId, "수정된 본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 수정하면 NOT_FOUND 예외가 발생한다.")
    void updatePost_nonExistingPost_throwsNotFound() {
        // when & then
        assertThatThrownBy(() -> postService.updatePost(memberId, zoneId, 999L, "수정된 본문", List.of()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== deletePost - 성공 =====================

    @Test
    @DisplayName("작성자가 같은 Zone에서 게시글을 삭제하면 게시글과 모든 댓글이 DELETED로 변경된다.")
    void deletePost_ownerInSameZone_deletesPostAndAllComments() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long parentId = insertComment(postId, null);
        insertComment(postId, parentId);

        // when
        postService.deletePost(memberId, zoneId, postId);

        // then
        assertThat(findPostStatus(postId)).isEqualTo("DELETED");
        List<String> commentStatuses = jdbcTemplate.queryForList(
                "SELECT status FROM comment WHERE post_id = ?", String.class, postId);
        assertThat(commentStatuses).hasSize(2).containsOnly("DELETED");
    }

    @Test
    @DisplayName("게시글을 삭제하면 게시글과 댓글의 수정 일시가 같은 삭제 시각으로 갱신된다.")
    void deletePost_withComments_updatesPostAndCommentsWithSameUpdatedAt() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertComment(postId, null);

        // when
        postService.deletePost(memberId, zoneId, postId);

        // then
        LocalDateTime postUpdatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM post WHERE post_id = ?", LocalDateTime.class, postId);
        LocalDateTime commentUpdatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM comment WHERE post_id = ?", LocalDateTime.class, postId);
        assertThat(postUpdatedAt).isAfter(NOW.minusHours(1));
        assertThat(commentUpdatedAt).isEqualTo(postUpdatedAt);
    }

    @Test
    @DisplayName("게시글을 삭제해도 이미지와 좋아요 데이터는 그대로 남는다.")
    void deletePost_withImagesAndLikes_keepsImagesAndLikes() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        insertImage(postId, validImageUrl("jpg"), 0);
        insertLike(postId, memberId);

        // when
        postService.deletePost(memberId, zoneId, postId);

        // then
        Long imageCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_image WHERE post_id = ?", Long.class, postId);
        Long likeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE post_id = ?", Long.class, postId);
        assertThat(imageCount).isEqualTo(1L);
        assertThat(likeCount).isEqualTo(1L);
    }

    // ===================== deletePost - 실패 =====================

    @Test
    @DisplayName("작성자가 아닌 회원이 게시글을 삭제하면 NOT_POST_OWNER 예외가 발생하고 게시글과 댓글은 유지된다.")
    void deletePost_notOwner_throwsNotPostOwnerAndKeepsData() {
        // given
        Long otherMemberId = insertMember("member2", zoneId, "ACTIVE");
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long commentId = insertComment(postId, null);

        // when & then
        assertThatThrownBy(() -> postService.deletePost(otherMemberId, zoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_POST_OWNER);
        assertThat(findPostStatus(postId)).isEqualTo("ACTIVE");
        assertThat(findCommentStatus(commentId)).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("다른 Zone에서 게시글을 삭제하면 ZONE_MISMATCH 예외가 발생하고 게시글과 댓글은 유지된다.")
    void deletePost_otherZone_throwsZoneMismatchAndKeepsData() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", NOW.minusHours(1));
        Long commentId = insertComment(postId, null);

        // when & then
        assertThatThrownBy(() -> postService.deletePost(memberId, otherZoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.ZONE_MISMATCH);
        assertThat(findPostStatus(postId)).isEqualTo("ACTIVE");
        assertThat(findCommentStatus(commentId)).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("이미 삭제된 게시글을 삭제하면 NOT_FOUND 예외가 발생한다.")
    void deletePost_deletedPost_throwsNotFound() {
        // given
        Long postId = insertPost(memberId, zoneId, "DELETED", NOW.minusHours(1));

        // when & then
        assertThatThrownBy(() -> postService.deletePost(memberId, zoneId, postId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 삭제하면 NOT_FOUND 예외가 발생한다.")
    void deletePost_nonExistingPost_throwsNotFound() {
        // when & then
        assertThatThrownBy(() -> postService.deletePost(memberId, zoneId, 999L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.NOT_FOUND);
    }

    // ===================== 테스트 데이터 헬퍼 =====================

    private String findPostStatus(Long postId) {
        return jdbcTemplate.queryForObject("SELECT status FROM post WHERE post_id = ?", String.class, postId);
    }

    private String findPostContent(Long postId) {
        return jdbcTemplate.queryForObject("SELECT content FROM post WHERE post_id = ?", String.class, postId);
    }

    private List<String> findImageUrls(Long postId) {
        return jdbcTemplate.queryForList(
                "SELECT image_url FROM post_image WHERE post_id = ? ORDER BY display_order", String.class, postId);
    }

    private String findCommentStatus(Long commentId) {
        return jdbcTemplate.queryForObject("SELECT status FROM comment WHERE comment_id = ?", String.class, commentId);
    }

    private Long insertComment(Long postId, Long parentCommentId) {
        return insertAndReturnKey(
                """
                INSERT INTO comment (post_id, member_id, resident_type, parent_comment_id, content, status, created_at, updated_at)
                VALUES (?, ?, 'RESIDENT', ?, ?, ?, ?, ?)
                """,
                postId, memberId, parentCommentId, "댓글 본문", "ACTIVE", NOW, NOW
        );
    }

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

    private void updateProfileImage(Long targetMemberId, String profileImageUrl) {
        jdbcTemplate.update(
                "UPDATE member SET profile_image_url = ? WHERE member_id = ?",
                profileImageUrl, targetMemberId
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

    private Long insertPostWithUpdatedAt(Long writerId, Long zoneId, LocalDateTime createdAt, LocalDateTime updatedAt) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", LATITUDE, LONGITUDE, "ACTIVE", createdAt, updatedAt
        );
    }

    private void insertImage(Long postId, String imageUrl, int displayOrder) {
        jdbcTemplate.update(
                "INSERT INTO post_image (post_id, image_url, display_order) VALUES (?, ?, ?)",
                postId, imageUrl, displayOrder
        );
    }

    private void insertLike(Long postId, Long likerId) {
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                postId, likerId, NOW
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