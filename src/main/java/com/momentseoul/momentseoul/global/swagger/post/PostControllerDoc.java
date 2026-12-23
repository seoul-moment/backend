package com.momentseoul.momentseoul.global.swagger.post;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.controller.dto.request.PostCreateRequest;
import com.momentseoul.momentseoul.post.controller.dto.request.PostUpdateRequest;
import com.momentseoul.momentseoul.post.controller.dto.response.PostAvailabilityResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostCreateResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostDetailResponse;
import com.momentseoul.momentseoul.post.controller.dto.response.PostFeedResponse;
import com.momentseoul.momentseoul.post.domain.PostSort;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Posts", description = "📰 게시글 API - 피드 목록, 게시글 조회·작성·수정·삭제 API")
public interface PostControllerDoc {

    @Operation(
            summary = "게시글 작성 가능 여부 조회",
            description = "현재 위치 Zone에 최근 24시간 이내 작성한 글이 있는지 확인하고, 작성할 수 없으면 작성 가능 시각을 반환합니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "작성 가능 여부 조회 성공")
    @ApiErrorCodes(
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostAvailabilityResponse> checkAvailability(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone
    );

    @Operation(
            summary = "게시글 작성",
            description = "현재 위치 Zone에 게시글을 작성합니다. 작성 위치·Zone·주민/방문객 구분은 서버가 자동으로 저장하며, "
                    + "같은 Zone에는 마지막 작성 후 24시간이 지나야 다시 작성할 수 있습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "게시글 작성 성공")
    @ApiErrorCodes(
            post = {PostError.INVALID_CONTENT, PostError.INVALID_IMAGE_COUNT, PostError.WRITE_COOLDOWN},
            image = {ImageError.INVALID_IMAGE_URL},
            member = {MemberError.NOT_FOUND, MemberError.INACTIVE_MEMBER},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostCreateResponse> createPost(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) CurrentLocation location,
            PostCreateRequest request
    );

    @Operation(
            summary = "피드 목록 조회",
            description = "현재 위치 Zone의 게시글을 최신순 또는 인기순으로 조회하며, keyword로 본문을 검색할 수 있습니다. 첫 페이지는 cursor 없이 요청하고, "
                    + "다음 페이지는 응답의 nextCursor를 cursor로 전달합니다. 다음 페이지에서도 keyword와 sort는 첫 페이지와 같게 전달합니다. hasNext가 false면 마지막 페이지입니다. "
                    + "삭제된 게시글은 제외되며 작성 위치 좌표는 반환하지 않습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "피드 목록 조회 성공")
    @ApiErrorCodes(
            member = {MemberError.NOT_FOUND},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostFeedResponse> getFeed(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "본문 검색어 (공백 제외 최대 50자, 생략하면 전체 조회)", example = "카페") String keyword,
            @Parameter(description = "정렬 기준 (LATEST: 최신순, POPULAR: 좋아요 많은 순)", example = "LATEST") PostSort sort,
            @Parameter(description = "이전 페이지 마지막 게시글 ID (첫 페이지는 생략)", example = "120") Long cursor,
            @Parameter(description = "조회할 게시글 수 (1~50, 기본 20)", example = "20") int size
    );

    @Operation(
            summary = "내가 쓴 글 목록 조회",
            description = "로그인 회원이 현재 위치 Zone에 작성한 게시글을 최신순으로 조회합니다. "
                    + "다른 Zone에 작성한 글과 삭제된 글은 제외됩니다. "
                    + "페이지네이션과 응답 형식은 피드 목록 조회와 같습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "내가 쓴 글 목록 조회 성공")
    @ApiErrorCodes(
            member = {MemberError.NOT_FOUND},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostFeedResponse> getMyPosts(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "이전 페이지 마지막 게시글 ID (첫 페이지는 생략)", example = "120") Long cursor,
            @Parameter(description = "조회할 게시글 수 (1~50, 기본 20)", example = "20") int size
    );

    @Operation(
            summary = "게시글 상세 조회",
            description = "현재 위치 Zone에 속한 게시글의 상세 정보를 조회합니다. "
                    + "현재 위치 Zone과 게시글의 Zone이 다르면 조회할 수 없으며 작성 위치 좌표는 반환하지 않습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "게시글 상세 조회 성공")
    @ApiErrorCodes(
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            member = {MemberError.NOT_FOUND},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PostDetailResponse> getPost(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId
    );

    @Operation(
            summary = "게시글 수정",
            description = "작성자 본인이 현재 위치 Zone에 속한 게시글의 본문과 이미지 목록을 수정합니다. "
                    + "이미지 목록은 요청한 목록으로 전체 교체되며, 작성 위치·Zone·주민/방문객 구분은 변경되지 않습니다. "
                    + "요청자가 작성자가 아니거나 현재 위치 Zone과 게시글의 Zone이 다르면 수정할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "게시글 수정 성공")
    @ApiErrorCodes(
            post = {PostError.NOT_FOUND, PostError.NOT_POST_OWNER, PostError.ZONE_MISMATCH,
                    PostError.INVALID_CONTENT, PostError.INVALID_IMAGE_COUNT},
            image = {ImageError.INVALID_IMAGE_URL},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> updatePost(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId,
            PostUpdateRequest request
    );

    @Operation(
            summary = "게시글 삭제",
            description = "작성자 본인이 현재 위치 Zone에 속한 게시글을 삭제합니다. "
                    + "요청자가 작성자가 아니거나 현재 위치 Zone과 게시글의 Zone이 다르면 삭제할 수 없으며 "
                    + "게시글과 해당 게시글의 모든 댓글이 함께 삭제(soft delete)됩니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "게시글 삭제 성공")
    @ApiErrorCodes(
            post = {PostError.NOT_FOUND, PostError.NOT_POST_OWNER, PostError.ZONE_MISMATCH},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> deletePost(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId
    );
}