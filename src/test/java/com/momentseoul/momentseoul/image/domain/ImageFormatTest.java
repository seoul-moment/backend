package com.momentseoul.momentseoul.image.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import java.nio.charset.StandardCharsets;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class ImageFormatTest {

    @Test
    @DisplayName("JPEG 매직 바이트가 주어지면 JPEG 포맷과 jpg 확장자 및 image/jpeg 타입을 반환한다.")
    void detect_jpegMagicBytes_returnsJpeg() {
        // given
        byte[] header = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};

        // when
        ImageFormat format = ImageFormat.detect(header);

        // then
        assertThat(format).isEqualTo(ImageFormat.JPEG);
        assertThat(format.getExtension()).isEqualTo("jpg");
        assertThat(format.getContentType()).isEqualTo("image/jpeg");
    }

    @Test
    @DisplayName("PNG 매직 바이트가 주어지면 PNG 포맷과 png 확장자 및 image/png 타입을 반환한다.")
    void detect_pngMagicBytes_returnsPng() {
        // given
        byte[] header = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A};

        // when
        ImageFormat format = ImageFormat.detect(header);

        // then
        assertThat(format).isEqualTo(ImageFormat.PNG);
        assertThat(format.getExtension()).isEqualTo("png");
        assertThat(format.getContentType()).isEqualTo("image/png");
    }

    @Test
    @DisplayName("WEBP 매직 바이트가 주어지면 WEBP 포맷과 webp 확장자 및 image/webp 타입을 반환한다.")
    void detect_webpMagicBytes_returnsWebp() {
        // given
        byte[] header = new byte[]{
                'R', 'I', 'F', 'F',
                0x24, 0x00, 0x00, 0x00,
                'W', 'E', 'B', 'P'
        };

        // when
        ImageFormat format = ImageFormat.detect(header);

        // then
        assertThat(format).isEqualTo(ImageFormat.WEBP);
        assertThat(format.getExtension()).isEqualTo("webp");
        assertThat(format.getContentType()).isEqualTo("image/webp");
    }

    @Test
    @DisplayName("RIFF로 시작하지만 WEBP 시그니처가 아닌 헤더는 UNSUPPORTED_FORMAT 예외가 발생한다.")
    void detect_riffNonWebpHeader_throwsUnsupportedFormat() {
        // given
        byte[] waveHeader = new byte[]{
                'R', 'I', 'F', 'F',
                0x24, 0x00, 0x00, 0x00,
                'W', 'A', 'V', 'E'
        };

        // when & then
        assertThatThrownBy(() -> ImageFormat.detect(waveHeader))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.UNSUPPORTED_FORMAT);
    }

    @Test
    @DisplayName("GIF 매직 바이트처럼 허용되지 않은 이미지 형식은 UNSUPPORTED_FORMAT 예외가 발생한다.")
    void detect_gifHeader_throwsUnsupportedFormat() {
        // given
        byte[] gifHeader = "GIF89a123456".getBytes(StandardCharsets.US_ASCII);

        // when & then
        assertThatThrownBy(() -> ImageFormat.detect(gifHeader))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.UNSUPPORTED_FORMAT);
    }

    @Test
    @DisplayName("헤더가 null이면 UNSUPPORTED_FORMAT 예외가 발생한다.")
    void detect_nullHeader_throwsUnsupportedFormat() {
        // given & when & then
        assertThatThrownBy(() -> ImageFormat.detect(null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.UNSUPPORTED_FORMAT);
    }

    @Test
    @DisplayName("헤더 길이가 너무 짧으면 UNSUPPORTED_FORMAT 예외가 발생한다.")
    void detect_tooShortHeader_throwsUnsupportedFormat() {
        // given
        byte[] shortHeader = new byte[]{(byte) 0xFF, (byte) 0xD8};

        // when & then
        assertThatThrownBy(() -> ImageFormat.detect(shortHeader))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.UNSUPPORTED_FORMAT);
    }
}
