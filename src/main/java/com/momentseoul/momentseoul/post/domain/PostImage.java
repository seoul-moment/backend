package com.momentseoul.momentseoul.post.domain;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.exception.PostError;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

import static java.util.Objects.requireNonNull;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class PostImage {

    private Long postImageId;
    private Long postId;
    private String imageUrl;
    private Integer displayOrder;

    public static PostImage create(
            Long postId,
            String imageUrl,
            Integer displayOrder
    ){
        validateImageUrl(imageUrl);
        validateDisplayOrder(displayOrder);

        PostImage postImage = new PostImage();
        postImage.postId = requireNonNull(postId);
        postImage.imageUrl = imageUrl;
        postImage.displayOrder = displayOrder;

        return postImage;
    }

    private static void validateDisplayOrder(Integer displayOrder) {
        if (displayOrder < 0 || displayOrder > 4) {
            throw new CoreException(PostError.INVALID_POST_INFO);
        }
    }

    private static void validateImageUrl(String imageUrl) {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new CoreException(PostError.INVALID_POST_INFO);
        }
    }

}
