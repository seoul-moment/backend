package com.momentseoul.momentseoul.ai.controller.dto.response;

import com.momentseoul.momentseoul.ai.domain.AiBriefing;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.OffsetDateTime;
import java.time.ZoneId;

// 동네 브리핑 응답 DTO
public record AiBriefingResponse(
        @Schema(description = "동네 분위기 요약 또는 안내 문구", example = "오늘 강남구는 선릉역 근처 조용한 카페 이야기가 많아요.")
        String summary,
        @Schema(description = "브리핑 생성 일시")
        OffsetDateTime generatedAt
) {

    public static AiBriefingResponse of(AiBriefing briefing, ZoneId timeZone) {
        return new AiBriefingResponse(
                briefing.summary(),
                briefing.generatedAt().atZone(timeZone).toOffsetDateTime()
        );
    }
}
