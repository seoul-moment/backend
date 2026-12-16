package com.momentseoul.momentseoul.image.controller;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.multipart;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.image.util.ImageUrlValidator;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.support.AwsEmulatorTestContainer;
import java.nio.charset.StandardCharsets;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockMultipartFile;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import software.amazon.awssdk.services.s3.S3Client;
import software.amazon.awssdk.services.s3.model.HeadObjectRequest;
import software.amazon.awssdk.services.s3.model.HeadObjectResponse;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@ApiTest
@RequiredArgsConstructor
class ImageControllerTest {

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final ImageUrlValidator imageUrlValidator;
    private final StorageProperties storageProperties;
    private final S3Client s3Client;
    private final ObjectMapper objectMapper;

    @DynamicPropertySource
    static void registerStorageProperties(DynamicPropertyRegistry registry) {
        AwsEmulatorTestContainer.registerProperties(registry);
    }

    @Test
    @DisplayName("인증된 사용자가 유효한 이미지를 업로드하면 200 OK와 공개 이미지 URL을 반환하고 S3 저장소에 저장된다.")
    void uploadImage_authenticatedValidJpeg_returnsPublicImageUrl() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0, 0x00, 0x10};
        MockMultipartFile file = new MockMultipartFile("file", "cafe.jpg", "image/jpeg", jpegBytes);

        // when
        MvcResult result = mockMvc.perform(multipart("/api/v1/images")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.imageUrl").isNotEmpty())
                .andReturn();

        // then
        JsonNode root = objectMapper.readTree(result.getResponse().getContentAsString());
        String imageUrl = root.path("data").path("imageUrl").asString();
        assertThat(imageUrlValidator.isValid(imageUrl)).isTrue();

        String key = imageUrl.substring((storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/").length());
        HeadObjectResponse head = s3Client.headObject(
                HeadObjectRequest.builder().bucket(storageProperties.bucket()).key(key).build()
        );
        assertThat(head.contentType()).isEqualTo("image/jpeg");
        assertThat(head.contentLength()).isEqualTo((long) jpegBytes.length);
    }

    @Test
    @DisplayName("인증 토큰 없이 이미지 업로드를 요청하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void uploadImage_unauthenticated_returns401() throws Exception {
        // given
        byte[] jpegBytes = new byte[]{(byte) 0xFF, (byte) 0xD8, (byte) 0xFF, (byte) 0xE0};
        MockMultipartFile file = new MockMultipartFile("file", "cafe.jpg", "image/jpeg", jpegBytes);

        // when & then
        mockMvc.perform(multipart("/api/v1/images").file(file))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("비어 있는 파일을 업로드하면 400 상태와 EMPTY_FILE 에러를 반환한다.")
    void uploadImage_emptyFile_returns400EmptyFile() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);
        MockMultipartFile emptyFile = new MockMultipartFile("file", "empty.jpg", "image/jpeg", new byte[0]);

        // when & then
        mockMvc.perform(multipart("/api/v1/images")
                        .file(emptyFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.EMPTY_FILE.getCode()));
    }

    @Test
    @DisplayName("지원하지 않는 형식의 파일을 업로드하면 400 상태와 UNSUPPORTED_FORMAT 에러를 반환한다.")
    void uploadImage_unsupportedFormat_returns400UnsupportedFormat() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);
        MockMultipartFile textFile = new MockMultipartFile(
                "file",
                "fake.jpg",
                "image/jpeg",
                "not-an-image".getBytes(StandardCharsets.UTF_8)
        );

        // when & then
        mockMvc.perform(multipart("/api/v1/images")
                        .file(textFile)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.UNSUPPORTED_FORMAT.getCode()));
    }

    @Test
    @DisplayName("10MB를 초과하는 이미지를 업로드하면 400 상태와 FILE_SIZE_EXCEEDED 에러를 반환한다.")
    void uploadImage_exceeding10Mb_returns400FileSizeExceeded() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);
        byte[] oversized = new byte[(10 * 1024 * 1024) + 1];
        oversized[0] = (byte) 0xFF;
        oversized[1] = (byte) 0xD8;
        oversized[2] = (byte) 0xFF;
        MockMultipartFile file = new MockMultipartFile("file", "large.jpg", "image/jpeg", oversized);

        // when & then
        mockMvc.perform(multipart("/api/v1/images")
                        .file(file)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ImageError.FILE_SIZE_EXCEEDED.getCode()));
    }

    @Test
    @DisplayName("file 파트 없이 업로드 요청을 보내면 400 상태와 INVALID_REQUEST 에러를 반환한다.")
    void uploadImage_missingFilePart_returns400InvalidRequest() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(multipart("/api/v1/images")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.INVALID_REQUEST.getCode()));
    }

    @Test
    @DisplayName("OpenAPI 명세(/v3/api-docs)에 이미지 업로드 API가 Images 태그와 @ApiErrorCodes 기반 에러 예시 응답으로 문서화된다.")
    void apiDocs_includesImageUploadEndpointUnderImagesTag() throws Exception {
        // given & when & then
        mockMvc.perform(get("/v3/api-docs"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.tags[0]").value("Images"))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.summary").value("이미지 업로드"))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['200'].content['application/json']").exists())
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['400'].content['application/json'].examples['I_001'].value.result").value("ERROR"))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['400'].content['application/json'].examples['I_001'].value.error.code").value(ImageError.EMPTY_FILE.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['400'].content['application/json'].examples['I_002'].value.error.code").value(ImageError.FILE_SIZE_EXCEEDED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['400'].content['application/json'].examples['I_003'].value.error.code").value(ImageError.UNSUPPORTED_FORMAT.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['401'].content['application/json'].examples['G_004'].value.error.code").value(CommonError.UNAUTHORIZED.getCode()))
                .andExpect(jsonPath("$.paths['/api/v1/images'].post.responses['500'].content['application/json'].examples['I_004'].value.error.code").value(ImageError.UPLOAD_FAILED.getCode()));
    }
}
