package com.momentseoul.momentseoul.post.service;

import com.momentseoul.momentseoul.comment.mapper.CommentMapper;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.util.ImageUrlValidator;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostDetailResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedItemResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedResponse;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.post.domain.PostImage;
import com.momentseoul.momentseoul.post.domain.PostSort;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.post.mapper.PostMapper;
import com.momentseoul.momentseoul.postlike.mapper.PostLikeMapper;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.stream.IntStream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class PostService {

    private final PostMapper postMapper;
    private final MemberMapper memberMapper;
    private final PostLikeMapper postLikeMapper;
    private final CommentMapper commentMapper;
    private final ImageUrlValidator imageUrlValidator;
    private final Clock clock;

    // ===================== 작성 가능 여부 조회 =====================

    @Transactional(readOnly = true)
    public PostAvailabilityResponse checkAvailability(Long memberId, Long zoneId) {
        return findCooldownEndTime(memberId, zoneId)
                .map(PostAvailabilityResponse::unavailableUntil)
                .orElseGet(PostAvailabilityResponse::availableNow);
    }

    // ===================== 게시글 작성 =====================

    @Transactional
    public Long createPost(
            Long memberId,
            Long zoneId,
            Double latitude,
            Double longitude,
            String content,
            List<String> imageUrls
    ) {
        List<String> urls = (imageUrls == null) ? List.of() : imageUrls;

        // 1. 본문·이미지 개수 검증 (Domain)
        Post.validateContent(content);
        Post.validateImageCount(urls.size());

        // 2. 이미지 URL이 우리 저장소 URL인지 검증
        urls.forEach(imageUrlValidator::validate);

        // 3. 같은 Zone 24시간 제한 확인 → 위반 시 429
        findCooldownEndTime(memberId, zoneId).ifPresent(availableAt -> {
            throw new CoreException(PostError.WRITE_COOLDOWN, Map.of("availableAt", availableAt));
        });

        // 4. 회원 조회 → 탈퇴 여부 확인 → 주민/방문객 판정
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();
        ResidentType residentType = member.determineResidentType(zoneId);

        // 5. 게시글 저장
        Post post = Post.create(memberId, residentType, zoneId, content, latitude, longitude);
        postMapper.save(post);

        // 6. 이미지 저장 (0장이면 호출하지 않음)
        if (!urls.isEmpty()) {
            List<PostImage> images = IntStream.range(0, urls.size())
                    .mapToObj(i -> PostImage.create(post.getPostId(), urls.get(i), i))
                    .toList();
            postMapper.saveImages(images);
        }

        return post.getPostId();
    }

    // ===================== 피드 목록 조회 =====================

    @Transactional(readOnly = true)
    public PostFeedResponse getFeed(
            Long memberId,
            Long zoneId,
            String keyword,
            PostSort sort,
            Long cursor,
            int size
    ) {
        // 1. 조회 개수·검색어 검증 → 개수가 1~50 범위를 벗어나거나 검색어가 50자를 초과하면 400
        validateFeedSize(size);
        String searchKeyword = normalizeKeyword(keyword);

        // 2. 다음 페이지 존재 여부를 알기 위해 size + 1개 조회 (현재 Zone의 ACTIVE 게시글, sort 순)
        List<Post> posts = postMapper.findFeed(zoneId, searchKeyword, sort, cursor, size + 1);

        return toFeedResponse(posts, memberId, size);
    }

    // ===================== 내가 쓴 글 목록 조회 =====================

    @Transactional(readOnly = true)
    public PostFeedResponse getMyPosts(Long memberId, Long zoneId, Long cursor, int size) {
        // 1. 조회 개수 검증 → 1~50 범위를 벗어나면 400
        validateFeedSize(size);

        // 2. 다음 페이지 존재 여부를 알기 위해 size + 1개 조회 (현재 Zone에 본인이 쓴 ACTIVE 게시글, post_id 내림차순)
        List<Post> posts = postMapper.findAllByMemberIdAndZoneId(memberId, zoneId, cursor, size + 1);

        return toFeedResponse(posts, memberId, size);
    }

    // ===================== 게시글 상세 조회 =====================

    @Transactional(readOnly = true)
    public PostDetailResponse getPost(Long memberId, Long zoneId, String zoneName, Long postId) {
        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 열람 가능 여부 검증 → 다른 Zone의 글이면 403
        post.validateReadableIn(zoneId);

        // 3. 작성자 조회 (탈퇴 회원도 row는 남아 있으므로 조회됨)
        Member author = memberMapper.findById(post.getMemberId())
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));

        // 4. 이미지 URL 목록 (display_order 순)
        List<String> imageUrls = postMapper.findImageUrlsByPostId(postId);

        // 5. 좋아요 수 / 요청 회원의 좋아요 여부
        long likeCount = postLikeMapper.countByPostId(postId);
        boolean liked = postLikeMapper.existsByPostIdAndMemberId(postId, memberId);

        // 6. 응답 DTO 변환 (2번 검증으로 현재 Zone = 게시글 Zone이 보장되므로 현재 Zone 이름을 그대로 사용)
        return PostDetailResponse.of(post, zoneName, author, imageUrls, likeCount, liked, memberId, clock.getZone());
    }

    // ===================== 게시글 수정 =====================

    @Transactional
    public void updatePost(Long memberId, Long zoneId, Long postId, String content, List<String> imageUrls) {
        List<String> urls = (imageUrls == null) ? List.of() : imageUrls;

        // 1. 게시글 조회 → 없거나 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 작성자 본인·현재 위치 Zone·본문 검증 후 본문과 수정 일시 변경 (Domain)
        post.update(memberId, zoneId, content);

        // 3. 이미지 개수 검증 및 우리 저장소 URL인지 검증
        Post.validateImageCount(urls.size());
        urls.forEach(imageUrlValidator::validate);

        // 4. 변경된 본문과 수정 일시를 DB에 반영 (작성 위치·Zone·resident_type은 변경하지 않음)
        postMapper.updateContent(post);

        // 5. 이미지 목록 전체 교체 (기존 이미지 삭제 후 요청 순서대로 다시 저장)
        postMapper.deleteImagesByPostId(postId);
        if (!urls.isEmpty()) {
            List<PostImage> images = IntStream.range(0, urls.size())
                    .mapToObj(i -> PostImage.create(postId, urls.get(i), i))
                    .toList();
            postMapper.saveImages(images);
        }
    }

    // ===================== 게시글 삭제 =====================

    @Transactional
    public void deletePost(Long memberId, Long zoneId, Long postId) {
        // 1. 게시글 조회 → 없거나 이미 삭제된 글이면 404
        Post post = postMapper.findById(postId)
                .orElseThrow(() -> new CoreException(PostError.NOT_FOUND));

        // 2. 작성자 본인·현재 위치 Zone 검증 후 soft delete (Domain)
        post.delete(memberId, zoneId);

        // 3. 변경된 게시글 상태를 DB에 반영
        postMapper.updateStatus(post);

        // 4. 게시글의 모든 댓글 soft delete (게시글과 같은 삭제 시각 사용)
        commentMapper.deleteAllByPostId(post.getPostId(), post.getUpdatedAt());
    }

    // ===================== 내부 헬퍼 =====================

    /**
     * 아직 작성 제한 중이면 작성 가능 시각을, 작성할 수 있으면 빈 Optional을 반환한다.
     */
    private Optional<OffsetDateTime> findCooldownEndTime(Long memberId, Long zoneId) {
        LocalDateTime now = LocalDateTime.now(clock);
        return postMapper.findLatestActiveCreatedAt(memberId, zoneId)
                .map(latest -> latest.plusHours(24))
                .filter(availableAt -> availableAt.isAfter(now))
                .map(availableAt -> availableAt.atZone(clock.getZone()).toOffsetDateTime());
    }

    /**
     * size + 1개까지 조회한 게시글을 한 페이지 분량의 응답 DTO로 변환한다.
     */
    private PostFeedResponse toFeedResponse(List<Post> posts, Long memberId, int size) {
        // 1. size보다 많이 조회되면 다음 페이지가 있으므로 초과분 1개는 응답에서 제외
        boolean hasNext = posts.size() > size;
        List<Post> pagePosts = hasNext ? posts.subList(0, size) : posts;

        // 2. 게시글마다 작성자·이미지·좋아요·댓글 정보를 모아 응답 DTO로 변환
        List<PostFeedItemResponse> items = pagePosts.stream()
                .map(post -> toFeedItem(post, memberId))
                .toList();

        // 3. 다음 커서 = 이번 페이지 마지막 게시글 ID (마지막 페이지면 null)
        Long nextCursor = hasNext ? pagePosts.getLast().getPostId() : null;

        return PostFeedResponse.of(items, nextCursor, hasNext);
    }

    /**
     * 피드 게시글 1건에 필요한 작성자·이미지·좋아요·댓글 정보를 조회해 응답 DTO로 변환한다.
     */
    private PostFeedItemResponse toFeedItem(Post post, Long memberId) {
        Long postId = post.getPostId();

        // 작성자 (탈퇴 회원도 row는 남아 있으므로 조회됨)
        Member author = memberMapper.findById(post.getMemberId())
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));

        // 이미지 URL 목록 (display_order 순 → 첫 번째가 대표 이미지)
        List<String> imageUrls = postMapper.findImageUrlsByPostId(postId);

        // 좋아요 수 / 요청 회원의 좋아요 여부 / 삭제되지 않은 댓글 수
        long likeCount = postLikeMapper.countByPostId(postId);
        boolean liked = postLikeMapper.existsByPostIdAndMemberId(postId, memberId);
        long commentCount = commentMapper.countByPostId(postId);

        return PostFeedItemResponse.of(post, author, imageUrls, likeCount, liked, commentCount, clock.getZone());
    }

    /**
     * 앞뒤 공백을 제거하고, 남은 글자가 없으면 전체 조회를 뜻하는 null을 반환한다.
     */
    private String normalizeKeyword(String keyword) {
        if (keyword == null || keyword.isBlank()) {
            return null;
        }
        String stripped = keyword.strip();
        // 이모지 1개를 1자로 세기 위해 length() 대신 codePointCount()를 사용한다
        if (stripped.codePointCount(0, stripped.length()) > 50) {
            throw new CoreException(CommonError.INVALID_REQUEST);
        }
        return stripped;
    }

    private void validateFeedSize(int size) {
        if (size < 1 || size > 50) {
            throw new CoreException(CommonError.INVALID_REQUEST);
        }
    }
}