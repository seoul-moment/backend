package com.momentseoul.momentseoul.global.swagger.zone;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.zone.controller.dto.response.CurrentLocationResponse;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.Parameters;
import io.swagger.v3.oas.annotations.enums.ParameterIn;
import io.swagger.v3.oas.annotations.media.Schema;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Locations", description = "📍 위치 API - 현재 위치(Zone) 조회, 등록 동네 변경 API")
public interface LocationControllerDoc {

    @Operation(
            summary = "현재 위치 정보 조회",
            description = "현재 좌표의 서울시 서비스 지역 여부와 Zone 정보를 조회합니다. 비로그인 상태로도 호출할 수 있습니다. "
                    + "로그인 상태이면 현재 Zone과 등록 동네를 비교해 일치하면 RESIDENT, 다르거나 등록 동네가 없으면 VISITOR를 반환합니다. "
                    + "비로그인이거나 서울 밖(자치구 경계선 위 포함)이면 residentType은 null입니다. "
                    + "서울 밖이어도 에러가 아닌 200 OK와 inServiceArea false(zoneId, zoneName null)로 응답합니다."
    )
    @SecurityRequirements
    @Parameters({
            @Parameter(in = ParameterIn.HEADER, name = "X-Latitude", required = true,
                    description = "현재 위치 위도", example = "37.4979", schema = @Schema(type = "number")),
            @Parameter(in = ParameterIn.HEADER, name = "X-Longitude", required = true,
                    description = "현재 위치 경도", example = "127.0276", schema = @Schema(type = "number"))
    })
    @ApiResponse(responseCode = "200", description = "현재 위치 정보 조회 성공")
    @ApiErrorCodes(
            zone = {ZoneError.MISSING_LOCATION_HEADER, ZoneError.INVALID_COORDINATE},
            member = {MemberError.NOT_FOUND, MemberError.INACTIVE_MEMBER},
            common = {CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<CurrentLocationResponse> getCurrentLocation(
            @Parameter(hidden = true) Long memberId,
            @Parameter(hidden = true) Zone zone
    );
}
