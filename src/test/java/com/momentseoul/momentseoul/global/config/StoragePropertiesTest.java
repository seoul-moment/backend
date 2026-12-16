package com.momentseoul.momentseoul.global.config;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StoragePropertiesTest {

    @Test
    @DisplayName("유효한 스토리지 설정으로 생성하면 endpoint와 publicUrl의 끝 슬래시가 제거되고 공백 trustStorePath는 null로 정규화된다.")
    void create_validProperties_normalizesUrlsAndTrustStorePath() {
        // given & when
        StorageProperties properties = new StorageProperties(
                "http://seaweedfs:8333///",
                "https://images.momentseoul.site/",
                " moment-seoul-images ",
                " us-east-1 ",
                "access",
                "secret",
                "   "
        );

        // then
        assertThat(properties.endpoint()).isEqualTo("http://seaweedfs:8333");
        assertThat(properties.publicUrl()).isEqualTo("https://images.momentseoul.site");
        assertThat(properties.bucket()).isEqualTo("moment-seoul-images");
        assertThat(properties.region()).isEqualTo("us-east-1");
        assertThat(properties.trustStorePath()).isNull();
    }

    @Test
    @DisplayName("endpoint가 비어 있으면 IllegalArgumentException이 발생한다.")
    void create_blankEndpoint_throwsIllegalArgumentException() {
        // given & when & then
        assertThatThrownBy(() -> new StorageProperties(
                " ",
                "https://images.momentseoul.site",
                "moment-seoul-images",
                "us-east-1",
                "access",
                "secret",
                null
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage.endpoint");
    }

    @Test
    @DisplayName("publicUrl이 null이면 IllegalArgumentException이 발생한다.")
    void create_nullPublicUrl_throwsIllegalArgumentException() {
        // given & when & then
        assertThatThrownBy(() -> new StorageProperties(
                "http://seaweedfs:8333",
                null,
                "moment-seoul-images",
                "us-east-1",
                "access",
                "secret",
                null
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage.public-url");
    }

    @Test
    @DisplayName("bucket이 비어 있으면 IllegalArgumentException이 발생한다.")
    void create_blankBucket_throwsIllegalArgumentException() {
        // given & when & then
        assertThatThrownBy(() -> new StorageProperties(
                "http://seaweedfs:8333",
                "https://images.momentseoul.site",
                "",
                "us-east-1",
                "access",
                "secret",
                null
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage.bucket");
    }

    @Test
    @DisplayName("publicUrl에 http 또는 https 스킴이 없으면 IllegalArgumentException이 발생한다.")
    void create_publicUrlWithoutHttpScheme_throwsIllegalArgumentException() {
        // given & when & then
        assertThatThrownBy(() -> new StorageProperties(
                "http://seaweedfs:8333",
                "images.momentseoul.site",
                "moment-seoul-images",
                "us-east-1",
                "access",
                "secret",
                null
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage.public-url");
    }

    @Test
    @DisplayName("endpoint가 올바른 URL 형식이 아니면 IllegalArgumentException이 발생한다.")
    void create_malformedEndpoint_throwsIllegalArgumentException() {
        // given & when & then
        assertThatThrownBy(() -> new StorageProperties(
                "http://bad host:8333",
                "https://images.momentseoul.site",
                "moment-seoul-images",
                "us-east-1",
                "access",
                "secret",
                null
        ))
                .isInstanceOf(IllegalArgumentException.class)
                .hasMessageContaining("storage.endpoint");
    }
}
