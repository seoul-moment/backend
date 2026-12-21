package com.momentseoul.momentseoul.zone.controller.dto.response;

import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.zone.domain.Zone;
import io.swagger.v3.oas.annotations.media.Schema;

public record CurrentLocationResponse(
        @Schema(description = "서울시 서비스 지역 여부", example = "true")
        boolean inServiceArea,

        @Schema(description = "현재 위치 Zone ID (서비스 지역 밖이면 null)", example = "1", nullable = true)
        Long zoneId,

        @Schema(description = "현재 위치 Zone 이름 (서비스 지역 밖이면 null)", example = "강남구", nullable = true)
        String zoneName,

        @Schema(description = "주민/방문객 구분 (RESIDENT, VISITOR) (비로그인 또는 서비스 지역 밖이면 null)",
                example = "RESIDENT", nullable = true)
        ResidentType residentType
) {

    public static CurrentLocationResponse inServiceArea(Zone zone, ResidentType residentType) {
        return new CurrentLocationResponse(true, zone.getZoneId(), zone.getZoneName(), residentType);
    }

    public static CurrentLocationResponse outOfServiceArea() {
        return new CurrentLocationResponse(false, null, null, null);
    }
}
