package com.momentseoul.momentseoul.comment.controller.dto.response;

import java.util.List;

// 댓글 목록 조회 응답 DTO (원 댓글 작성순, 각 원 댓글 아래 대댓글 작성순)
public record CommentListResponse(
        List<CommentResponse> comments
) {

    public static CommentListResponse of(List<CommentResponse> comments) {
        return new CommentListResponse(comments);
    }
}
