package com.momentseoul.momentseoul.post.controller.dto.response;

public record PostCreateResponse(
        Long postId
) {

    public static PostCreateResponse of(Long postId) {
        return new PostCreateResponse(postId);
    }
}