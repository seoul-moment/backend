package com.momentseoul.momentseoul.ai.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record AiQuestionRequest(
        @Schema(description = "질문 (공백 포함 1~200자)", example = "선릉역 근처 조용한 카페 추천해줘")
        String question
) {
}