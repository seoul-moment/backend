package com.momentseoul.momentseoul.comment.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record CommentUpdateRequest(
        @Schema(description = "수정할 댓글 본문 (공백 포함 1~500자)", example = "여기 붕어빵 아직도 팔아요")
        String content
) {
}
