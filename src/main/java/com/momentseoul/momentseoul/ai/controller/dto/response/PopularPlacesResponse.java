package com.momentseoul.momentseoul.ai.controller.dto.response;

import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 동네 인기 장소 응답 DTO
public record PopularPlacesResponse(
        @Schema(description = "언급 게시글이 많은 순 (최대 5개, 없으면 빈 배열)")
        List<PopularPlaceResponse> places
) {

    public static PopularPlacesResponse of(List<PopularPlace> places) {
        return new PopularPlacesResponse(places.stream()
                .map(PopularPlaceResponse::of)
                .toList());
    }
}
