package com.momentseoul.momentseoul.postlike.controller.dto.response;

public record PostLikeToggleResponse(
        boolean liked,
        long likeCount
) {

    public static PostLikeToggleResponse of(boolean liked, long likeCount) {
        return new PostLikeToggleResponse(liked, likeCount);
    }
}