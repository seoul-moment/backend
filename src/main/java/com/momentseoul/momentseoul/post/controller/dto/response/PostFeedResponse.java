package com.momentseoul.momentseoul.post.controller.dto.response;

import java.util.List;

// 피드 목록 조회 응답 DTO (커서 기반 페이지네이션)
public record PostFeedResponse(
        List<PostFeedItemResponse> posts,
        Long nextCursor,
        boolean hasNext
) {

    public static PostFeedResponse of(List<PostFeedItemResponse> posts, Long nextCursor, boolean hasNext) {
        return new PostFeedResponse(posts, nextCursor, hasNext);
    }
}