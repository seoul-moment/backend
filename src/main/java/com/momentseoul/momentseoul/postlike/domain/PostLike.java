package com.momentseoul.momentseoul.postlike.domain;

import com.momentseoul.momentseoul.post.domain.Post;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import java.time.LocalDateTime;

import static java.util.Objects.requireNonNull;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostLike {

    private Long postLikeId;
    private Long postId;
    private Long memberId;
    private LocalDateTime createdAt;

    public static PostLike create(Post post, Long memberId, Long currentZoneId) {
        requireNonNull(post);
        post.validateReadableIn(currentZoneId);

        PostLike postLike = new PostLike();
        postLike.postId = requireNonNull(post.getPostId());
        postLike.memberId = requireNonNull(memberId);
        postLike.createdAt = LocalDateTime.now();
        return postLike;
    }
}
