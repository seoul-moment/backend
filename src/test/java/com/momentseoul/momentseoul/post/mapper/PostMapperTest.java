package com.momentseoul.momentseoul.post.mapper;

import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.domain.PostImage;
import com.momentseoul.momentseoul.post.domain.PostSort;
import com.momentseoul.momentseoul.post.domain.PostStatus;
import com.momentseoul.momentseoul.support.RepositoryTest;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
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
class PostMapperTest {

    private final PostMapper postMapper;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long otherZoneId;
    private Long memberId;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        otherZoneId = insertZone("마포구");
        memberId = insertMember("member1");
    }

    // ===================== save =====================

    @Test
    @DisplayName("게시글을 저장하면 PK가 채번되어 객체에 채워진다.")
    void save_newPost_fillsGeneratedPostId() {
        // given
        Post post = Post.create(memberId, ResidentType.RESIDENT, zoneId, "본문", 37.4979, 127.0276);

        // when
        postMapper.save(post);

        // then
        assertThat(post.getPostId()).isNotNull();
    }

    // ===================== saveImages =====================

    @Test
    @DisplayName("이미지 목록을 저장하면 전달한 순서대로 display_order가 저장된다.")
    void saveImages_threeImages_persistsWithDisplayOrder() {
        // given
        Post post = Post.create(memberId, ResidentType.RESIDENT, zoneId, "본문", 37.4979, 127.0276);
        postMapper.save(post);
        List<PostImage> images = List.of(
                PostImage.create(post.getPostId(), "https://storage.test/bucket/a.jpg", 0),
                PostImage.create(post.getPostId(), "https://storage.test/bucket/b.png", 1),
                PostImage.create(post.getPostId(), "https://storage.test/bucket/c.webp", 2)
        );

        // when
        postMapper.saveImages(images);

        // then
        List<String> savedUrls = jdbcTemplate.queryForList(
                "SELECT image_url FROM post_image WHERE post_id = ? ORDER BY display_order",
                String.class, post.getPostId()
        );
        assertThat(savedUrls).containsExactly(
                "https://storage.test/bucket/a.jpg",
                "https://storage.test/bucket/b.png",
                "https://storage.test/bucket/c.webp"
        );
    }

    // ===================== findLatestActiveCreatedAt =====================

    @Test
    @DisplayName("같은 회원과 Zone의 ACTIVE 글이 여러 개면 가장 최근 작성 시각을 반환한다.")
    void findLatestActiveCreatedAt_multiplePosts_returnsLatest() {
        // given
        LocalDateTime older = LocalDateTime.of(2026, 12, 15, 10, 0);
        LocalDateTime latest = LocalDateTime.of(2026, 12, 17, 10, 0);
        insertPost(memberId, zoneId, "ACTIVE", older);
        insertPost(memberId, zoneId, "ACTIVE", latest);

        // when
        Optional<LocalDateTime> result = postMapper.findLatestActiveCreatedAt(memberId, zoneId);

        // then
        assertThat(result).contains(latest);
    }

    @Test
    @DisplayName("작성한 글이 없으면 빈 Optional을 반환한다.")
    void findLatestActiveCreatedAt_noPost_returnsEmpty() {
        // given (아무 글도 넣지 않음)

        // when
        Optional<LocalDateTime> result = postMapper.findLatestActiveCreatedAt(memberId, zoneId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("삭제된 글은 최근 작성 시각 계산에서 제외된다.")
    void findLatestActiveCreatedAt_deletedPost_isIgnored() {
        // given
        LocalDateTime activeCreatedAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        LocalDateTime deletedCreatedAt = LocalDateTime.of(2026, 12, 17, 10, 0);
        insertPost(memberId, zoneId, "ACTIVE", activeCreatedAt);
        insertPost(memberId, zoneId, "DELETED", deletedCreatedAt);

        // when
        Optional<LocalDateTime> result = postMapper.findLatestActiveCreatedAt(memberId, zoneId);

        // then
        assertThat(result).contains(activeCreatedAt);
    }

    @Test
    @DisplayName("다른 Zone에 작성한 글은 최근 작성 시각 계산에서 제외된다.")
    void findLatestActiveCreatedAt_otherZonePost_isIgnored() {
        // given
        LocalDateTime sameZoneCreatedAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        LocalDateTime otherZoneCreatedAt = LocalDateTime.of(2026, 12, 17, 10, 0);
        insertPost(memberId, zoneId, "ACTIVE", sameZoneCreatedAt);
        insertPost(memberId, otherZoneId, "ACTIVE", otherZoneCreatedAt);

        // when
        Optional<LocalDateTime> result = postMapper.findLatestActiveCreatedAt(memberId, zoneId);

        // then
        assertThat(result).contains(sameZoneCreatedAt);
    }

    // ===================== findById =====================

    @Test
    @DisplayName("ACTIVE 게시글을 조회하면 저장된 필드가 Post 도메인으로 매핑된다.")
    void findById_activePost_returnsPost() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        Long postId = insertPost(memberId, zoneId, "ACTIVE", createdAt);

        // when
        Optional<Post> result = postMapper.findById(postId);

        // then
        assertThat(result).hasValueSatisfying(post -> {
            assertThat(post.getPostId()).isEqualTo(postId);
            assertThat(post.getMemberId()).isEqualTo(memberId);
            assertThat(post.getZoneId()).isEqualTo(zoneId);
            assertThat(post.getResidentType()).isEqualTo(ResidentType.RESIDENT);
            assertThat(post.getContent()).isEqualTo("게시글 본문");
            assertThat(post.getStatus()).isEqualTo(PostStatus.ACTIVE);
            assertThat(post.getCreatedAt()).isEqualTo(createdAt);
            assertThat(post.getUpdatedAt()).isEqualTo(createdAt);
        });
    }

    @Test
    @DisplayName("삭제된 게시글을 조회하면 빈 Optional을 반환한다.")
    void findById_deletedPost_returnsEmpty() {
        // given
        Long postId = insertPost(memberId, zoneId, "DELETED", LocalDateTime.of(2026, 12, 15, 10, 0));

        // when
        Optional<Post> result = postMapper.findById(postId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("존재하지 않는 게시글을 조회하면 빈 Optional을 반환한다.")
    void findById_nonExistingPost_returnsEmpty() {
        // when
        Optional<Post> result = postMapper.findById(999L);

        // then
        assertThat(result).isEmpty();
    }

    // ===================== findImageUrlsByPostId =====================

    @Test
    @DisplayName("이미지를 저장 순서와 다르게 넣어도 display_order 오름차순으로 URL을 반환한다.")
    void findImageUrlsByPostId_unorderedImages_returnsUrlsOrderedByDisplayOrder() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        insertImage(postId, "https://storage.test/bucket/c.webp", 2);
        insertImage(postId, "https://storage.test/bucket/a.jpg", 0);
        insertImage(postId, "https://storage.test/bucket/b.png", 1);

        // when
        List<String> result = postMapper.findImageUrlsByPostId(postId);

        // then
        assertThat(result).containsExactly(
                "https://storage.test/bucket/a.jpg",
                "https://storage.test/bucket/b.png",
                "https://storage.test/bucket/c.webp"
        );
    }

    @Test
    @DisplayName("다른 게시글의 이미지는 조회 결과에 포함되지 않는다.")
    void findImageUrlsByPostId_otherPostImages_areExcluded() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        Long otherPostId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 16, 10, 0));
        insertImage(postId, "https://storage.test/bucket/mine.jpg", 0);
        insertImage(otherPostId, "https://storage.test/bucket/other.jpg", 0);

        // when
        List<String> result = postMapper.findImageUrlsByPostId(postId);

        // then
        assertThat(result).containsExactly("https://storage.test/bucket/mine.jpg");
    }

    @Test
    @DisplayName("이미지가 없는 게시글이면 빈 리스트를 반환한다.")
    void findImageUrlsByPostId_noImage_returnsEmptyList() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));

        // when
        List<String> result = postMapper.findImageUrlsByPostId(postId);

        // then
        assertThat(result).isNotNull().isEmpty();
    }

    // ===================== findAllByMemberIdAndZoneId =====================

    @Test
    @DisplayName("내가 쓴 글을 조회하면 현재 Zone에 본인이 쓴 ACTIVE 게시글만 post_id 내림차순으로 반환한다.")
    void findAllByMemberIdAndZoneId_mixedPosts_returnsOnlyOwnActivePostsInZone() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        Long otherMemberId = insertMember("member2");
        Long first = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        Long second = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        insertPost(memberId, zoneId, "DELETED", createdAt);
        insertPost(memberId, otherZoneId, "ACTIVE", createdAt);
        insertPost(otherMemberId, zoneId, "ACTIVE", createdAt);

        // when
        List<Post> result = postMapper.findAllByMemberIdAndZoneId(memberId, zoneId, null, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(second, first);
    }

    @Test
    @DisplayName("커서와 limit을 전달하면 커서보다 작은 post_id의 내 글을 limit개만 반환한다.")
    void findAllByMemberIdAndZoneId_withCursorAndLimit_returnsNextPosts() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        insertPost(memberId, zoneId, "ACTIVE", createdAt);
        Long second = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        Long third = insertPost(memberId, zoneId, "ACTIVE", createdAt);

        // when
        List<Post> result = postMapper.findAllByMemberIdAndZoneId(memberId, zoneId, third, 1);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(second);
    }

    // ===================== findFeed =====================

    @Test
    @DisplayName("피드를 조회하면 현재 Zone의 ACTIVE 게시글만 post_id 내림차순으로 반환한다.")
    void findFeed_mixedPosts_returnsOnlySameZoneActivePostsOrderedByPostIdDesc() {
        // given
        Long first = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        Long second = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 16, 10, 0));
        insertPost(memberId, zoneId, "DELETED", LocalDateTime.of(2026, 12, 16, 11, 0));
        insertPost(memberId, otherZoneId, "ACTIVE", LocalDateTime.of(2026, 12, 16, 12, 0));
        Long third = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 17, 10, 0));

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(third, second, first);
    }

    @Test
    @DisplayName("커서를 전달하면 커서보다 작은 post_id의 게시글만 반환한다.")
    void findFeed_withCursor_returnsPostsBeforeCursor() {
        // given
        Long first = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        Long second = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 16, 10, 0));
        Long third = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 17, 10, 0));

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.LATEST, third, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(second, first);
    }

    @Test
    @DisplayName("limit보다 게시글이 많으면 최신 게시글부터 limit개만 반환한다.")
    void findFeed_morePostsThanLimit_returnsLatestPostsUpToLimit() {
        // given
        insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        Long second = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 16, 10, 0));
        Long third = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 17, 10, 0));

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.LATEST, null, 2);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(third, second);
    }

    @Test
    @DisplayName("피드 게시글은 저장된 필드가 Post 도메인으로 매핑된다.")
    void findFeed_activePost_mapsPostFields() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 15, 10, 0);
        Long postId = insertPost(memberId, zoneId, "ACTIVE", createdAt);

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(result).singleElement().satisfies(post -> {
            assertThat(post.getPostId()).isEqualTo(postId);
            assertThat(post.getMemberId()).isEqualTo(memberId);
            assertThat(post.getZoneId()).isEqualTo(zoneId);
            assertThat(post.getResidentType()).isEqualTo(ResidentType.RESIDENT);
            assertThat(post.getContent()).isEqualTo("게시글 본문");
            assertThat(post.getStatus()).isEqualTo(PostStatus.ACTIVE);
            assertThat(post.getCreatedAt()).isEqualTo(createdAt);
        });
    }

    @Test
    @DisplayName("현재 Zone에 게시글이 없으면 빈 리스트를 반환한다.")
    void findFeed_noPost_returnsEmptyList() {
        // given
        insertPost(memberId, otherZoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.LATEST, null, 20);

        // then
        assertThat(result).isNotNull().isEmpty();
    }

    @Test
    @DisplayName("검색어를 전달하면 본문에 검색어가 있는 현재 Zone의 게시글만 반환한다.")
    void findFeed_withKeyword_returnsMatchingPostsInZone() {
        // given
        Long matched = insertPostWithContent(zoneId, "성수 Cafe 추천");
        insertPostWithContent(zoneId, "산책로 추천");
        insertPostWithContent(otherZoneId, "망원 cafe 추천");

        // when
        List<Post> result = postMapper.findFeed(zoneId, "cafe", PostSort.LATEST, null, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(matched);
    }

    @ParameterizedTest
    @ValueSource(strings = {"50%", "a_b", "\\"})
    @DisplayName("검색어의 특수 문자는 와일드카드가 아닌 일반 문자로 검색한다.")
    void findFeed_specialCharacterKeyword_isMatchedLiterally(String keyword) {
        // given
        Long matched = insertPostWithContent(zoneId, "본문 " + keyword + " 끝");
        insertPostWithContent(zoneId, "본문 50 axb 끝");

        // when
        List<Post> result = postMapper.findFeed(zoneId, keyword, PostSort.LATEST, null, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(matched);
    }

    @Test
    @DisplayName("인기순으로 조회하면 좋아요가 많은 순으로, 좋아요 수가 같으면 최신순으로 반환한다.")
    void findFeed_popular_returnsPostsOrderedByLikeCount() {
        // given
        Long liked = insertPostWithContent(zoneId, "본문");
        Long older = insertPostWithContent(zoneId, "본문");
        Long newer = insertPostWithContent(zoneId, "본문");
        insertLike(liked);

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.POPULAR, null, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(liked, newer, older);
    }

    @Test
    @DisplayName("인기순에서 커서를 전달하면 post_id가 더 커도 좋아요가 적은 게시글을 반환한다.")
    void findFeed_popularWithCursor_returnsPostsAfterCursor() {
        // given
        Long older = insertPostWithContent(zoneId, "본문");
        Long liked = insertPostWithContent(zoneId, "본문");
        Long newer = insertPostWithContent(zoneId, "본문");
        insertLike(liked);

        // when
        List<Post> result = postMapper.findFeed(zoneId, null, PostSort.POPULAR, liked, 20);

        // then
        assertThat(result).extracting(Post::getPostId).containsExactly(newer, older);
    }

    // ===================== updateStatus =====================

    @Test
    @DisplayName("삭제 처리한 게시글의 상태를 저장하면 DB의 status와 updated_at이 갱신된다.")
    void updateStatus_deletedPost_persistsStatusAndUpdatedAt() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 17, 10, 0);
        Long postId = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        Post post = postMapper.findById(postId).orElseThrow();
        post.delete(memberId, zoneId);

        // when
        int updated = postMapper.updateStatus(post);

        // then
        assertThat(updated).isEqualTo(1);
        String status = jdbcTemplate.queryForObject(
                "SELECT status FROM post WHERE post_id = ?", String.class, postId);
        LocalDateTime updatedAt = jdbcTemplate.queryForObject(
                "SELECT updated_at FROM post WHERE post_id = ?", LocalDateTime.class, postId);
        assertThat(status).isEqualTo("DELETED");
        assertThat(updatedAt).isAfter(createdAt);
    }

    // ===================== updateContent =====================

    @Test
    @DisplayName("수정한 게시글의 본문을 저장하면 DB의 content와 updated_at이 갱신되고 작성 위치와 resident_type은 유지된다.")
    void updateContent_updatedPost_persistsContentAndUpdatedAt() {
        // given
        LocalDateTime createdAt = LocalDateTime.of(2026, 12, 17, 10, 0);
        Long postId = insertPost(memberId, zoneId, "ACTIVE", createdAt);
        Post post = postMapper.findById(postId).orElseThrow();
        post.update(memberId, zoneId, "수정된 본문");

        // when
        int updated = postMapper.updateContent(post);

        // then
        assertThat(updated).isEqualTo(1);
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT content, updated_at, zone_id, latitude, longitude, resident_type, created_at FROM post WHERE post_id = ?",
                postId
        );
        assertThat(saved.get("content")).isEqualTo("수정된 본문");
        assertThat((LocalDateTime) saved.get("updated_at")).isAfter(createdAt);
        assertThat(saved.get("zone_id")).isEqualTo(zoneId);
        assertThat(saved.get("latitude")).isEqualTo(37.4979);
        assertThat(saved.get("longitude")).isEqualTo(127.0276);
        assertThat(saved.get("resident_type")).isEqualTo("RESIDENT");
        assertThat(saved.get("created_at")).isEqualTo(createdAt);
    }

    @Test
    @DisplayName("삭제된 게시글의 본문 수정을 저장하면 갱신되지 않는다.")
    void updateContent_deletedPost_doesNotUpdate() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 17, 10, 0));
        Post post = postMapper.findById(postId).orElseThrow();
        post.update(memberId, zoneId, "수정된 본문");
        jdbcTemplate.update("UPDATE post SET status = 'DELETED' WHERE post_id = ?", postId);

        // when
        int updated = postMapper.updateContent(post);

        // then
        assertThat(updated).isZero();
        String content = jdbcTemplate.queryForObject(
                "SELECT content FROM post WHERE post_id = ?", String.class, postId);
        assertThat(content).isEqualTo("게시글 본문");
    }

    // ===================== deleteImagesByPostId =====================

    @Test
    @DisplayName("게시글의 이미지를 일괄 삭제하면 해당 게시글의 이미지만 삭제된다.")
    void deleteImagesByPostId_postWithImages_deletesOnlyTargetPostImages() {
        // given
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        Long otherPostId = insertPost(memberId, otherZoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 11, 0));
        insertImage(postId, "https://storage.test/bucket/a.jpg", 0);
        insertImage(postId, "https://storage.test/bucket/b.jpg", 1);
        insertImage(otherPostId, "https://storage.test/bucket/other.jpg", 0);

        // when
        postMapper.deleteImagesByPostId(postId);

        // then
        assertThat(postMapper.findImageUrlsByPostId(postId)).isEmpty();
        assertThat(postMapper.findImageUrlsByPostId(otherPostId))
                .containsExactly("https://storage.test/bucket/other.jpg");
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
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", "ACTIVE", now, now
        );
    }

    private Long insertPost(Long writerId, Long zoneId, String status, LocalDateTime createdAt) {
        return insertAndReturnKey(
                """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                writerId, "RESIDENT", zoneId, "게시글 본문", 37.4979, 127.0276, status, createdAt, createdAt
        );
    }

    private Long insertPostWithContent(Long zoneId, String content) {
        Long postId = insertPost(memberId, zoneId, "ACTIVE", LocalDateTime.of(2026, 12, 15, 10, 0));
        jdbcTemplate.update("UPDATE post SET content = ? WHERE post_id = ?", content, postId);
        return postId;
    }

    private void insertLike(Long postId) {
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                postId, memberId, LocalDateTime.of(2026, 12, 15, 11, 0)
        );
    }

    private void insertImage(Long postId, String imageUrl, int displayOrder) {
        jdbcTemplate.update(
                "INSERT INTO post_image (post_id, image_url, display_order) VALUES (?, ?, ?)",
                postId, imageUrl, displayOrder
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