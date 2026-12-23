package com.momentseoul.momentseoul.ai.controller.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 동네 추천 Q&A 응답 DTO
public record AiQuestionResponse(
        @Schema(description = "대화 ID (이어서 질문할 때 요청에 포함)", example = "3f0c1c52-6a53-4a0e-9b7e-0d5a3c1f7e21")
        String conversationId,

        @Schema(description = "답변 제목, 되묻는 질문 또는 안내 문구", example = "선릉역 근처에서는 조용한 골목 카페가 자주 언급돼요")
        String title,

        @Schema(description = "답변 설명")
        String description,

        @Schema(description = "근거 게시글 (최대 5개, 안내·되묻기·결과 없음이면 빈 배열)")
        List<AiAnswerPostResponse> posts,

        @Schema(description = "오늘 남은 질문 횟수", example = "19")
        int remainingCount
) {

    public static AiQuestionResponse of(
            String conversationId,
            String title,
            String description,
            List<AiAnswerPostResponse> posts,
            int remainingCount
    ) {
        return new AiQuestionResponse(conversationId, title, description, posts, remainingCount);
    }

    public static AiQuestionResponse stationOutOfZone(String conversationId, String zoneName, int remainingCount) {
        return new AiQuestionResponse(
                conversationId,
                "질문하신 역은 현재 위치한 동네에 있지 않습니다.",
                "현재 위치한 " + zoneName + "에 있는 역으로 다시 질문해 주세요.",
                List.of(),
                remainingCount
        );
    }

    public static AiQuestionResponse stationNotFound(String conversationId, int remainingCount) {
        return new AiQuestionResponse(
                conversationId,
                "질문하신 역을 찾을 수 없습니다.",
                "역 이름을 확인한 뒤 다시 질문해 주세요.",
                List.of(),
                remainingCount
        );
    }

    public static AiQuestionResponse noMorePost(String conversationId, int remainingCount) {
        return new AiQuestionResponse(
                conversationId,
                "더 추천할 게시글을 찾지 못했습니다.",
                "이미 추천한 글 외에는 조건에 맞는 최근 게시글이 없습니다. 조건을 바꿔 질문해 주세요.",
                List.of(),
                remainingCount
        );
    }

    public static AiQuestionResponse noRelatedPost(String conversationId, int remainingCount) {
        return new AiQuestionResponse(
                conversationId,
                "질문과 관련된 게시글을 찾지 못했습니다.",
                "최근 14일 동안 작성된 동네 게시글에 관련 내용이 없습니다. 다른 질문을 해 주세요.",
                List.of(),
                remainingCount
        );
    }
}