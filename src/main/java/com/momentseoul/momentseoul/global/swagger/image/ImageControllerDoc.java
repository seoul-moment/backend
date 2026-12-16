package com.momentseoul.momentseoul.global.swagger.image;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.image.controller.dto.response.ImageUploadResponse;
import com.momentseoul.momentseoul.image.exception.ImageError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Images", description = "🖼️ 이미지 API - 이미지 업로드 API")
public interface ImageControllerDoc {

    @Operation(
            summary = "이미지 업로드",
            description = "이미지 파일(jpg, png, webp / 최대 10MB)을 검증 후 SeaweedFS에 업로드하고 공개 URL을 반환합니다."
    )
    @ApiResponse(responseCode = "200", description = "이미지 업로드 성공")
    @ApiErrorCodes(
            image = {
                    ImageError.EMPTY_FILE,
                    ImageError.FILE_SIZE_EXCEEDED,
                    ImageError.UNSUPPORTED_FORMAT,
                    ImageError.UPLOAD_FAILED
            },
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<ImageUploadResponse> uploadImage(
            @Parameter(description = "업로드할 이미지 파일 (jpg, png, webp / 최대 10MB)", required = true)
            MultipartFile file
    );
}
