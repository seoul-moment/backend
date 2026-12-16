package com.momentseoul.momentseoul.image.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.image.util.ImageUrlValidator;
import com.momentseoul.momentseoul.support.AwsEmulatorTestContainer;
import com.momentseoul.momentseoul.support.ServiceTest;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import software.amazon.awssdk.core.ResponseBytes;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.GetObjectRequest;
import software.amazon.awssdk.services.s3.model.GetObjectResponse;

@ServiceTest
@RequiredArgsConstructor
class ImageServiceTest {

    private final ImageService imageService;
    private final ImageUrlValidator imageUrlValidator;
    private final StorageProperties storageProperties;
    private final S3Client s3Client;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        AwsEmulatorTestContainer.registerProperties(registry);
    }

    @Test
    @DisplayName("유효한 JPEG 이미지를 업로드하면 S3 저장소에 image/jpeg로 저장되고 검증 가능한 공개 URL을 반환한다.")
    void uploadImage_validJpeg_uploadsToStorageAndReturnsPublicUrl() {
        // given
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10, 0x4A, 0x46};
        MockMultipartFile file = new MockMultipartFile("file", "photo.jpg", "application/octet-stream", jpegBytes);

        // when
        String imageUrl = imageService.uploadImage(file);

        // then
        assertThat(imageUrlValidator.isValid(imageUrl)).isTrue();
        assertThat(imageUrl).endsWith(".jpg");

        String key = extractKey(imageUrl);
        ResponseBytes<GetObjectResponse> stored = s3Client.getObjectAsBytes(
                GetObjectRequest.builder().bucket(storageProperties.bucket()).key(key).build()
        );
        assertThat(stored.response().contentType()).isEqualTo("image/jpeg");
        assertThat(stored.asByteArray()).isEqualTo(jpegBytes);
    }

    @Test
    @DisplayName("유효한 PNG 이미지를 업로드하면 S3 저장소에 image/png로 저장되고 공개 URL을 반환한다.")
    void uploadImage_validPng_uploadsToStorageAndReturnsPublicUrl() {
        // given
        byte[] pngBytes = new byte[]{(byte) 0x89, 0x50, 0x4E, 0x47, 0x0D, 0x0A, 0x1A, 0x0A, 0x00, 0x00};
        MockMultipartFile file = new MockMultipartFile("file", null, null, pngBytes);

        // when
        String imageUrl = imageService.uploadImage(file);

        // then
        assertThat(imageUrlValidator.isValid(imageUrl)).isTrue();
        assertThat(imageUrl).endsWith(".png");

        String key = extractKey(imageUrl);
        ResponseBytes<GetObjectResponse> stored = s3Client.getObjectAsBytes(
                GetObjectRequest.builder().bucket(storageProperties.bucket()).key(key).build()
        );
        assertThat(stored.response().contentType()).isEqualTo("image/png");
        assertThat(stored.asByteArray()).isEqualTo(pngBytes);
    }

    @Test
    @DisplayName("유효한 WEBP 이미지를 업로드하면 S3 저장소에 image/webp로 저장되고 공개 URL을 반환한다.")
    void uploadImage_validWebp_uploadsToStorageAndReturnsPublicUrl() {
        // given
        byte[] webpBytes = new byte[]{
                'R', 'I', 'F', 'F',
                0x24, 0x00, 0x00, 0x00,
                'W', 'E', 'B', 'P',
                'V', 'P', '8', ' '
        };
        MockMultipartFile file = new MockMultipartFile("file", "photo.webp", "image/webp", webpBytes);

        // when
        String imageUrl = imageService.uploadImage(file);

        // then
        assertThat(imageUrlValidator.isValid(imageUrl)).isTrue();
        assertThat(imageUrl).endsWith(".webp");

        String key = extractKey(imageUrl);
        ResponseBytes<GetObjectResponse> stored = s3Client.getObjectAsBytes(
                GetObjectRequest.builder().bucket(storageProperties.bucket()).key(key).build()
        );
        assertThat(stored.response().contentType()).isEqualTo("image/webp");
        assertThat(stored.asByteArray()).isEqualTo(webpBytes);
    }

    @Test
    @DisplayName("비어 있는 파일을 업로드하면 EMPTY_FILE 예외가 발생한다.")
    void uploadImage_emptyFile_throwsEmptyFile() {
        // given
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);

        // when & then
        assertThatThrownBy(() -> imageService.uploadImage(emptyFile))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.EMPTY_FILE);
    }

    @Test
    @DisplayName("정확히 10MB 크기의 유효한 이미지를 업로드하면 정상적으로 저장되고 공개 URL을 반환한다.")
    void uploadImage_exact10Mb_uploadsSuccessfully() {
        // given
        byte[] exact10Mb = new byte[10 * 1024 * 1024];
        exact10Mb[0] = (byte) 0xFF;
        exact10Mb[1] = (byte) 0xD8;
        exact10Mb[2] = (byte) 0xFF;
        MockMultipartFile file = new MockMultipartFile("file", "exact-10mb.jpg", "image/jpeg", exact10Mb);

        // when
        String imageUrl = imageService.uploadImage(file);

        // then
        assertThat(imageUrlValidator.isValid(imageUrl)).isTrue();

        String key = extractKey(imageUrl);
        ResponseBytes<GetObjectResponse> stored = s3Client.getObjectAsBytes(
                GetObjectRequest.builder().bucket(storageProperties.bucket()).key(key).build()
        );
        assertThat(stored.response().contentType()).isEqualTo("image/jpeg");
        assertThat(stored.response().contentLength()).isEqualTo((long) exact10Mb.length);
    }

    @Test
    @DisplayName("10MB를 초과하는 이미지를 업로드하면 FILE_SIZE_EXCEEDED 예외가 발생한다.")
    void uploadImage_exceeding10Mb_throwsFileSizeExceeded() {
        // given
        byte[] oversized = new byte[(10 * 1024 * 1024) + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile file = new MockMultipartFile("file", "large.jpg", "image/jpeg", oversized);

        // when & then
        assertThatThrownBy(() -> imageService.uploadImage(file))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.FILE_SIZE_EXCEEDED);
    }

    @Test
    @DisplayName("파일 확장자가 jpg라도 매직 바이트가 허용된 이미지 형식이 아니면 UNSUPPORTED_FORMAT 예외가 발생한다.")
    void uploadImage_spoofedExtensionWithTextContent_throwsUnsupportedFormat() {
        // given
        byte[] fakeBytes = "<html><script>alert(1)</script></html>".getBytes(StandardCharsets.UTF_8);
        MockMultipartFile file = new MockMultipartFile("file", "fake.jpg", "image/jpeg", fakeBytes);

        // when & then
        assertThatThrownBy(() -> imageService.uploadImage(file))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.UNSUPPORTED_FORMAT);
    }

    private String extractKey(String imageUrl) {
        String prefix = storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/";
        return imageUrl.substring(prefix.length());
    }
}
