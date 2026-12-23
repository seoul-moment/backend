package com.momentseoul.momentseoul.global.swagger.comment;

import com.momentseoul.momentseoul.comment.controller.dto.request.CommentCreateRequest;
import com.momentseoul.momentseoul.comment.controller.dto.request.CommentUpdateRequest;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentCreateResponse;
import com.momentseoul.momentseoul.comment.controller.dto.response.CommentListResponse;
import com.momentseoul.momentseoul.comment.exception.CommentError;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.post.exception.PostError;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Comments", description = "💬 댓글 API - 댓글·대댓글 조회, 작성, 수정, 삭제 API")
public interface CommentControllerDoc {

    @Operation(
            summary = "댓글 목록 조회",
            description = "현재 위치 Zone에 속한 게시글의 댓글 목록을 계층 구조로 조회합니다. "
                    + "원 댓글은 작성순으로 정렬되며, 각 원 댓글의 replies에 대댓글(depth 1)이 작성순으로 포함됩니다. "
                    + "삭제된 댓글은 조회되지 않으며, 탈퇴한 회원의 댓글은 작성자가 \"탈퇴한 회원\"으로 표시됩니다. "
                    + "residentType은 작성 시점의 주민(RESIDENT)/방문객(VISITOR) 구분입니다. "
                    + "mine은 요청 회원이 작성한 댓글 여부, edited는 수정 여부를 나타냅니다. "
                    + "현재 위치 Zone과 게시글의 Zone이 다르거나 삭제된 게시글이면 조회할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "댓글 목록 조회 성공")
    @ApiErrorCodes(
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<CommentListResponse> getComments(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId
    );

    @Operation(
            summary = "댓글 / 대댓글 작성",
            description = "현재 위치 Zone에 속한 게시글에 원 댓글 또는 대댓글을 작성합니다. "
                    + "parentCommentId를 생략하면 원 댓글, 지정하면 대댓글로 저장됩니다. "
                    + "대댓글은 depth 1까지만 허용되며, 대댓글에 답글을 달아도 원 댓글의 대댓글로 저장됩니다. "
                    + "현재 위치 Zone과 게시글의 Zone이 다르거나 삭제된 게시글에는 작성할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "댓글 작성 성공")
    @ApiErrorCodes(
            comment = {CommentError.INVALID_CONTENT, CommentError.INVALID_PARENT_COMMENT, CommentError.NOT_FOUND},
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            member = {MemberError.NOT_FOUND, MemberError.INACTIVE_MEMBER},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<CommentCreateResponse> createComment(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "게시글 ID", example = "1") Long postId,
            CommentCreateRequest request
    );

    @Operation(
            summary = "댓글 / 대댓글 수정",
            description = "작성자 본인이 현재 위치 Zone에 속한 게시글의 댓글 본문을 수정합니다. "
                    + "본문은 작성 시와 동일하게 공백 포함 1~500자여야 하며, 수정 시 수정 일시가 갱신됩니다. "
                    + "요청자가 작성자가 아니거나 현재 위치 Zone과 게시글의 Zone이 다르거나 삭제된 댓글이면 수정할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "댓글 수정 성공")
    @ApiErrorCodes(
            comment = {CommentError.NOT_FOUND, CommentError.NOT_COMMENT_OWNER, CommentError.INVALID_CONTENT},
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> updateComment(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "댓글 ID", example = "1") Long commentId,
            CommentUpdateRequest request
    );

    @Operation(
            summary = "댓글 / 대댓글 삭제",
            description = "작성자 본인이 현재 위치 Zone에 속한 게시글의 댓글을 삭제(soft delete)합니다. "
                    + "원 댓글을 삭제하면 해당 댓글의 대댓글도 모두 함께 삭제되며, 대댓글을 삭제하면 해당 대댓글만 삭제됩니다. "
                    + "요청자가 작성자가 아니거나 현재 위치 Zone과 게시글의 Zone이 다르면 삭제할 수 없습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "댓글 삭제 성공")
    @ApiErrorCodes(
            comment = {CommentError.NOT_FOUND, CommentError.NOT_COMMENT_OWNER},
            post = {PostError.NOT_FOUND, PostError.ZONE_MISMATCH},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> deleteComment(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            @Parameter(description = "댓글 ID", example = "1") Long commentId
    );
}