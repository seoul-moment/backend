package com.momentseoul.momentseoul.ai.controller.dto.response;

import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import io.swagger.v3.oas.annotations.media.Schema;

// 동네 인기 장소 1건 응답 DTO
public record PopularPlaceResponse(
        @Schema(description = "게시글 본문에 적힌 장소 이름", example = "서울숲")
        String name,
        @Schema(description = "장소를 언급한 최근 게시글 수", example = "12")
        int postCount
) {

    public static PopularPlaceResponse of(PopularPlace place) {
        return new PopularPlaceResponse(place.name(), place.postCount());
    }
}
