package com.momentseoul.momentseoul.comment.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.comment.controller.dto.request.CommentCreateRequest;
import com.momentseoul.momentseoul.comment.controller.dto.request.CommentUpdateRequest;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentCreateResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentListResponse;
import com.momentseoul.momentseoul.comment.service.CommentService;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.comment.CommentControllerDoc;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1")
@RequiredArgsConstructor
public class CommentController implements CommentControllerDoc {

    private final CommentService commentService;

    @Override
    @GetMapping("/posts/{postId}/comments")
    public ApiResponse<CommentListResponse> getComments(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId
    ) {
        return ApiResponse.success(commentService.getComments(memberId, zone.getZoneId(), postId));
    }

    @Override
    @PostMapping("/posts/{postId}/comments")
    public ApiResponse<CommentCreateResponse> createComment(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long postId,
            @RequestBody CommentCreateRequest request
    ) {
        Long commentId = commentService.createComment(
                memberId,
                zone.getZoneId(),
                postId,
                request.parentCommentId(),
                request.content()
        );
        return ApiResponse.success(CommentCreateResponse.of(commentId));
    }

    @Override
    @PatchMapping("/comments/{commentId}")
    public ApiResponse<Void> updateComment(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long commentId,
            @RequestBody CommentUpdateRequest request
    ) {
        commentService.updateComment(memberId, zone.getZoneId(), commentId, request.content());
        return ApiResponse.success();
    }

    @Override
    @DeleteMapping("/comments/{commentId}")
    public ApiResponse<Void> deleteComment(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @PathVariable Long commentId
    ) {
        commentService.deleteComment(memberId, zone.getZoneId(), commentId);
        return ApiResponse.success();
    }
}