package com.momentseoul.momentseoul.postlike.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.postlike.PostLikeControllerDoc;
import com.momentseoul.momentseoul.postlike.controller.dto.response.PostLikeToggleResponse;
import com.momentseoul.momentseoul.postlike.service.PostLikeService;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class PostLikeController implements PostLikeControllerDoc {

    private final PostLikeService postLikeService;

    @Override
    @PostMapping("/posts/{postId}/likes")
    public ApiResponse<PostLikeToggleResponse> toggleLike(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId
    ) {
        return ApiResponse.success(postLikeService.toggleLike(memberId, zone.getZoneId(), postId));
    }
}
