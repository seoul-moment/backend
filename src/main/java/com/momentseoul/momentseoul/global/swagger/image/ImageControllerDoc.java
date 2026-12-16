package com.momentseoul.momentseoul.global.swagger.image;

import com.momentseoul.momentseoul.image.controller.dto.response.ImageUploadResponse;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.media.Content;
import io.swagger.v3.oas.annotations.media.ExampleObject;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.responses.ApiResponses;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.http.MediaType;
import org.springframework.web.multipart.MultipartFile;

@Tag(name = "Images", description = "🖼️ 이미지 API - 이미지 업로드 API")
public interface ImageControllerDoc {

    @Operation(
            summary = "이미지 업로드",
            description = "이미지 파일(jpg, png, webp / 최대 10MB)을 검증 후 SeaweedFS에 업로드하고 공개 URL을 반환합니다."
    )
    @ApiResponses({
            @ApiResponse(responseCode = "200", description = "이미지 업로드 성공"),
            @ApiResponse(
                    responseCode = "400",
                    description = "I_001 - 빈 파일 / I_002 - 파일 크기 10MB 초과 / I_003 - 지원하지 않는 이미지 형식",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = com.momentseoul.momentseoul.global.response.ApiResponse.class),
                            examples = {
                                    @ExampleObject(
                                            name = "빈 파일 (I_001)",
                                            value = """
                                                    {
                                                      "result": "ERROR",
                                                      "data": null,
                                                      "error": {
                                                        "code": "I_001",
                                                        "message": "업로드할 이미지 파일이 비어 있습니다.",
                                                        "data": null
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "파일 크기 초과 (I_002)",
                                            value = """
                                                    {
                                                      "result": "ERROR",
                                                      "data": null,
                                                      "error": {
                                                        "code": "I_002",
                                                        "message": "이미지 크기는 10MB를 초과할 수 없습니다.",
                                                        "data": null
                                                      }
                                                    }
                                                    """
                                    ),
                                    @ExampleObject(
                                            name = "지원하지 않는 형식 (I_003)",
                                            value = """
                                                    {
                                                      "result": "ERROR",
                                                      "data": null,
                                                      "error": {
                                                        "code": "I_003",
                                                        "message": "지원하지 않는 이미지 형식입니다. (jpg, png, webp만 가능)",
                                                        "data": null
                                                      }
                                                    }
                                                    """
                                    )
                            }
                    )
            ),
            @ApiResponse(
                    responseCode = "401",
                    description = "G_004 - 인증이 필요함",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = com.momentseoul.momentseoul.global.response.ApiResponse.class),
                            examples = @ExampleObject(
                                    name = "인증 필요 (G_004)",
                                    value = """
                                            {
                                              "result": "ERROR",
                                              "data": null,
                                              "error": {
                                                "code": "G_004",
                                                "message": "인증이 필요합니다.",
                                                "data": null
                                              }
                                            }
                                            """
                            )
                    )
            ),
            @ApiResponse(
                    responseCode = "500",
                    description = "I_004 - 이미지 업로드 실패",
                    content = @Content(
                            mediaType = MediaType.APPLICATION_JSON_VALUE,
                            schema = @Schema(implementation = com.momentseoul.momentseoul.global.response.ApiResponse.class),
                            examples = @ExampleObject(
                                    name = "업로드 실패 (I_004)",
                                    value = """
                                            {
                                              "result": "ERROR",
                                              "data": null,
                                              "error": {
                                                "code": "I_004",
                                                "message": "이미지 업로드에 실패했습니다.",
                                                "data": null
                                              }
                                            }
                                            """
                            )
                    )
            )
    })
    com.momentseoul.momentseoul.global.response.ApiResponse<ImageUploadResponse> uploadImage(
            @Parameter(description = "업로드할 이미지 파일 (jpg, png, webp / 최대 10MB)", required = true)
            MultipartFile file
    );
}
