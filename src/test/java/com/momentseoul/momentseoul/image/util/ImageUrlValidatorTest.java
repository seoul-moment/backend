package com.momentseoul.momentseoul.image.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;

class ImageUrlValidatorTest {

    private final ImageUrlValidator validator = new ImageUrlValidator(new StorageProperties(
            "http://seaweedfs:8333",
            "https://images.momentseoul.site",
            "moment-seoul-images",
            "us-east-1",
            "access",
            "secret",
            null
    ));

    @ParameterizedTest
    @ValueSource(strings = {
            "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg",
            "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.png",
            "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.webp"
    })
    @DisplayName("서비스 저장소의 공개 도메인, 버킷, UUID 파일명 및 허용 확장자를 가진 URL은 검증을 통과한다.")
    void validate_validServiceImageUrl_succeeds(String imageUrl) {
        // given & when & then
        assertThat(validator.isValid(imageUrl)).isTrue();
        assertThatCode(() -> validator.validate(imageUrl)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("이미지 URL이 null이면 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_nullUrl_throwsInvalidImageUrl() {
        // given & when & then
        assertThatThrownBy(() -> validator.validate(null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("이미지 URL이 공백이면 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_blankUrl_throwsInvalidImageUrl() {
        // given & when & then
        assertThatThrownBy(() -> validator.validate("   "))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("외부 호스트의 이미지 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_externalHost_throwsInvalidImageUrl() {
        // given
        String url = "https://evil.example.com/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("userinfo로 도메인을 위장한 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_userinfoSpoofedUrl_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site@evil.com/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("유사 서브도메인으로 호스트를 위장한 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_similarHostSpoofing_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site.evil.com/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("스킴이 http로 다르면 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_differentScheme_throwsInvalidImageUrl() {
        // given
        String url = "http://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("버킷명이 일치하지 않는 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_differentBucket_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site/other-bucket/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("경로 탐색(..)이 포함된 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_pathTraversal_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site/moment-seoul-images/../secret/550e8400-e29b-41d4-a716-446655440000.jpg";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("쿼리스트링이 붙은 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_queryString_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg?download=true";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("허용되지 않은 확장자의 URL은 INVALID_IMAGE_URL 예외가 발생한다.")
    void validate_disallowedExtension_throwsInvalidImageUrl() {
        // given
        String url = "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.gif";

        // when & then
        assertThatThrownBy(() -> validator.validate(url))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }
}
