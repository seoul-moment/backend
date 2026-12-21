package com.momentseoul.momentseoul.global.swagger.postlike;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.postlike.controller.dto.response.PostLikeToggleResponse;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Likes", description = "❤️ 좋아요 API - 게시글 좋아요, 좋아요 취소 API")
public interface PostLikeControllerDoc {

    @Operation(
            summary = "게시글 좋아요 / 좋아요 취소",
            description = "현재 위치 Zone에 속한 게시글의 좋아요를 토글합니다. "
                    + "좋아요를 누르지 않은 게시글이면 좋아요를 저장하고, 이미 누른 게시글이면 좋아요를 취소(삭제)합니다. "
                    + "응답의 liked는 요청 후 좋아요 여부, likeCount는 요청 후 게시글의 전체 좋아요 수입니다. "
                    + "동시에 여러 번 요청해도 같은 게시글에 좋아요는 1건만 저장됩니다. "
                    + "현재 위치 Zone과 게시글의 Zone이 다르거나 삭제된 게시글이면 좋아요 및 좋아요 취소를 할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "좋아요 / 좋아요 취소 성공")
    @ApiErrorCodes(
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostLikeToggleResponse> toggleLike(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId
    );
}
