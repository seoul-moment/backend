package com.momentseoul.momentseoul.global.swagger.image;

import com.momentseoul.momentseoul.image.controller.dto.response.ImageUploadResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Images", description = "🖼️ 이미지 API - 이미지 업로드 API")
public interface ImageControllerDoc {

    @Operation(
            summary = "이미지 업로드",
            description = "이미지 파일(jpg, png, webp / 최대 10MB)을 검증 후 SeaweedFS에 업로드하고 공개 URL을 반환합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "이미지 업로드 성공"),
            @ApiResponse(responseCode = "400", description = "I_001 - 빈 파일 / I_002 - 파일 크기 10MB 초과 / I_003 - 지원하지 않는 이미지 형식"),
            @ApiResponse(responseCode = "401", description = "G_004 - 인증이 필요함"),
            @ApiResponse(responseCode = "500", description = "I_004 - 이미지 업로드 실패")
    })
    com.momentseoul.momentseoul.global.response.ApiResponse<ImageUploadResponse> uploadImage(
            @Parameter(description = "업로드할 이미지 파일 (jpg, png, webp / 최대 10MB)", required = true)
            MultipartFile file
    );
}
