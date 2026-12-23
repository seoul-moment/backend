package com.momentseoul.momentseoul.post.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.post.PostControllerDoc;
import com.momentseoul.momentseoul.post.controller.dto.request.PostCreateRequest;
import com.momentseoul.momentseoul.post.controller.dto.request.PostUpdateRequest;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostCreateResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostDetailResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedResponse;
import com.momentseoul.momentseoul.post.domain.PostSort;
import com.momentseoul.momentseoul.post.service.PostService;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/posts")
@RequiredArgsConstructor
public class PostController implements PostControllerDoc {

    private final PostService postService;

    @Override
    @GetMapping("/availability")
    public ApiResponse<PostAvailabilityResponse> checkAvailability(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone
    ) {
        return ApiResponse.success(postService.checkAvailability(memberId, zone.getZoneId()));
    }

    @Override
    @PostMapping
    public ApiResponse<PostCreateResponse> createPost(
            @LoginMemberId Long memberId,
            @CurrentZone CurrentLocation location,
            @RequestBody PostCreateRequest request
    ) {
        Long postId = postService.createPost(
                memberId,
                location.zone().getZoneId(),
                location.latitude(),
                location.longitude(),
                request.content(),
                request.imageUrls()
        );
        return ApiResponse.success(PostCreateResponse.of(postId));
    }

    @Override
    @GetMapping
    public ApiResponse<PostFeedResponse> getFeed(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @RequestParam(required = false) String keyword,
            @RequestParam(defaultValue = "LATEST") PostSort sort,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(postService.getFeed(memberId, zone.getZoneId(), keyword, sort, cursor, size));
    }

    @Override
    @GetMapping("/me")
    public ApiResponse<PostFeedResponse> getMyPosts(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @RequestParam(required = false) Long cursor,
            @RequestParam(defaultValue = "20") int size
    ) {
        return ApiResponse.success(postService.getMyPosts(memberId, zone.getZoneId(), cursor, size));
    }

    @Override
    @GetMapping("/{postId}")
    public ApiResponse<PostDetailResponse> getPost(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId
    ) {
        return ApiResponse.success(postService.getPost(memberId, zone.getZoneId(), zone.getZoneName(), postId));
    }

    @Override
    @PatchMapping("/{postId}")
    public ApiResponse<Void> updatePost(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId,
            @RequestBody PostUpdateRequest request
    ) {
        postService.updatePost(memberId, zone.getZoneId(), postId, request.content(), request.imageUrls());
        return ApiResponse.success();
    }

    @Override
    @DeleteMapping("/{postId}")
    public ApiResponse<Void> deletePost(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId
    ) {
        postService.deletePost(memberId, zone.getZoneId(), postId);
        return ApiResponse.success();
    }
}