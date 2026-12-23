package com.momentseoul.momentseoul.global.swagger.ai;

import com.momentseoul.momentseoul.ai.controller.dto.request.AiQuestionRequest;
import com.momentseoul.momentseoul.ai.controller.dto.response.AiBriefingResponse;
import com.momentseoul.momentseoul.ai.controller.dto.response.AiQuestionResponse;
import com.momentseoul.momentseoul.ai.controller.dto.response.PopularPlacesResponse;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "AI", description = "🤖 AI API - 동네 브리핑, 추천 Q&A, 인기 장소 API")
public interface AiControllerDoc {

    @Operation(
            summary = "동네 브리핑 조회",
            description = "현재 위치 Zone의 최근 7일 게시글을 요약한 한 문장을 반환합니다. "
                    + "브리핑은 Zone별로 30분 동안 같은 내용을 반환하며, 회원의 질문 횟수를 차감하지 않습니다. "
                    + "최근 게시글이 없으면 에러가 아닌 200 OK와 안내 문구로 응답합니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "브리핑 또는 안내 문구 반환 성공")
    @ApiErrorCodes(
            ai = {AiError.ANSWER_UNAVAILABLE},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<AiBriefingResponse> getBriefing(
            @Parameter(hidden = true) Zone zone
    );

    @Operation(
            summary = "동네 추천 질문",
            description = "현재 위치 Zone의 최근 14일 게시글만 근거로 질문에 답변합니다. "
                    + "질문에 역 이름(예: 선릉역)이 있으면 역 반경 500m 안에서 작성된 게시글만 사용합니다. "
                    + "질문한 역이 현재 Zone에 없거나, 역을 찾을 수 없거나, 관련 게시글이 없으면 "
                    + "에러가 아닌 200 OK와 안내 문구, 빈 posts로 응답합니다. "
                    + "응답의 conversationId를 다음 요청에 넣으면 최근 3턴의 대화를 참고해 답변합니다. "
                    + "대화는 마지막 질문부터 30분 동안 유지되며, 만료됐거나 잘못된 ID이면 새 대화로 처리합니다. "
                    + "질문이 모호하면 빈 posts와 함께 원하는 조건을 되묻습니다. "
                    + "회원별로 하루 20회(KST 자정 기준)까지 질문할 수 있으며, "
                    + "LLM을 호출하지 않은 답변과 호출에 실패한 질문은 횟수에 포함하지 않습니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "답변 또는 안내 문구 반환 성공")
    @ApiErrorCodes(
            ai = {AiError.INVALID_QUESTION, AiError.DAILY_LIMIT_EXCEEDED, AiError.ANSWER_UNAVAILABLE},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<AiQuestionResponse> askQuestion(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone,
            AiQuestionRequest request
    );

    @Operation(
            summary = "동네 인기 장소 조회",
            description = "현재 위치 Zone의 최근 14일 게시글에서 서로 다른 회원 2명 이상이 언급한 장소를 "
                    + "언급 게시글이 많은 순으로 최대 5개 반환합니다. "
                    + "결과는 Zone별로 30분 동안 같은 내용을 반환하며, 회원의 질문 횟수를 차감하지 않습니다. "
                    + "해당하는 장소가 없으면 에러가 아닌 200 OK와 빈 배열로 응답합니다."
    )
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "인기 장소 목록 반환 성공")
    @ApiErrorCodes(
            ai = {AiError.ANSWER_UNAVAILABLE},
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE, ZoneError.OUT_OF_SERVICE_AREA},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<PopularPlacesResponse> getPopularPlaces(
            @Parameter(hidden = true) Zone zone
    );
}