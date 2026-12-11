package com.momentseoul.momentseoul.post.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.exception.PostError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;

class PostImageTest {

    private static final String IMAGE_URL = "https://cdn.momentseoul.com/posts/1/0.png";

    @Test
    @DisplayName("게시글 ID, 이미지 URL, 노출 순서를 입력하면 게시글 이미지가 정상 생성된다.")
    void create_validInput_createsPostImage() {
        // given
        Long postId = 1L;

        // when
        PostImage postImage = PostImage.create(postId, IMAGE_URL, 0);

        // then
        assertThat(postImage.getPostImageId()).isNull();
        assertThat(postImage.getPostId()).isEqualTo(postId);
        assertThat(postImage.getImageUrl()).isEqualTo(IMAGE_URL);
        assertThat(postImage.getDisplayOrder()).isEqualTo(0);
    }

    @ParameterizedTest
    @ValueSource(ints = {0, 4})
    @DisplayName("노출 순서가 0 이상 4 이하이면 게시글 이미지가 정상 생성된다.")
    void create_displayOrderWithinRange_createsPostImage(int displayOrder) {
        // given & when & then
        assertThatCode(() -> PostImage.create(1L, IMAGE_URL, displayOrder)).doesNotThrowAnyException();
    }

    @ParameterizedTest
    @ValueSource(ints = {-1, 5})
    @DisplayName("노출 순서가 0 미만이거나 4를 초과하면 INVALID_POST_INFO 예외가 발생한다.")
    void create_displayOrderOutOfRange_throwsInvalidPostInfo(int displayOrder) {
        // given & when & then
        assertThatThrownBy(() -> PostImage.create(1L, IMAGE_URL, displayOrder))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_POST_INFO);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("이미지 URL이 null이거나 비어 있으면 INVALID_POST_INFO 예외가 발생한다.")
    void create_blankImageUrl_throwsInvalidPostInfo(String blankImageUrl) {
        // given & when & then
        assertThatThrownBy(() -> PostImage.create(1L, blankImageUrl, 0))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(PostError.INVALID_POST_INFO);
    }

    @Test
    @DisplayName("게시글 ID 없이 게시글 이미지를 생성하면 NullPointerException이 발생한다.")
    void create_nullPostId_throwsNullPointerException() {
        // given & when & then
        assertThatThrownBy(() -> PostImage.create(null, IMAGE_URL, 0))
                .isInstanceOf(NullPointerException.class);
    }
}
