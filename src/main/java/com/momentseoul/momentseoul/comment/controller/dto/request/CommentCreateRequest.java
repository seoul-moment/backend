package com.momentseoul.momentseoul.comment.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record CommentCreateRequest(
        @Schema(description = "댓글 본문 (공백 포함 1~500자)", example = "여기 붕어빵 맛있어요")
        String content,

        @Schema(description = "답글을 달 댓글 ID (원 댓글 작성 시 생략, 대댓글에 답글을 달아도 원 댓글 하위로 저장)",
                example = "1", nullable = true)
        Long parentCommentId
) {
}