package com.momentseoul.momentseoul.ai.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record AiQuestionRequest(
        @Schema(description = "질문 (공백 포함 1~200자)", example = "선릉역 근처 조용한 카페 추천해줘")
        String question,

        @Schema(description = "이전 응답에서 받은 대화 ID (없으면 새 대화 시작)", example = "3f0c1c52-6a53-4a0e-9b7e-0d5a3c1f7e21",
                nullable = true)
        String conversationId
) {
}