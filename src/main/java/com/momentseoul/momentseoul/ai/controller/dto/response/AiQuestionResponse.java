package com.momentseoul.momentseoul.ai.controller.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

// 동네 추천 Q&A 응답 DTO
public record AiQuestionResponse(
        @Schema(description = "답변 제목 또는 안내 문구", example = "선릉역 근처에서는 조용한 골목 카페가 자주 언급돼요")
        String title,

        @Schema(description = "답변 설명")
        String description,

        @Schema(description = "근거 게시글 (최대 5개, 역 안내·결과 없음이면 빈 배열)")
        List<AiAnswerPostResponse> posts,

        @Schema(description = "오늘 남은 질문 횟수", example = "19")
        int remainingCount
) {

    public static AiQuestionResponse of(
            String title,
            String description,
            List<AiAnswerPostResponse> posts,
            int remainingCount
    ) {
        return new AiQuestionResponse(title, description, posts, remainingCount);
    }

    public static AiQuestionResponse stationOutOfZone(String zoneName, int remainingCount) {
        return new AiQuestionResponse(
                "질문하신 역은 현재 위치한 동네에 있지 않습니다.",
                "현재 위치한 " + zoneName + "에 있는 역으로 다시 질문해 주세요.",
                List.of(),
                remainingCount
        );
    }

    public static AiQuestionResponse stationNotFound(int remainingCount) {
        return new AiQuestionResponse(
                "질문하신 역을 찾을 수 없습니다.",
                "역 이름을 확인한 뒤 다시 질문해 주세요.",
                List.of(),
                remainingCount
        );
    }

    public static AiQuestionResponse noRelatedPost(int remainingCount) {
        return new AiQuestionResponse(
                "질문과 관련된 게시글을 찾지 못했습니다.",
                "최근 14일 동안 작성된 동네 게시글에 관련 내용이 없습니다. 다른 질문을 해 주세요.",
                List.of(),
                remainingCount
        );
    }
}