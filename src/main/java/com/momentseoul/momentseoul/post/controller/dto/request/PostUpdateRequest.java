package com.momentseoul.momentseoul.post.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PostUpdateRequest(
        @Schema(description = "수정할 게시글 본문 (공백 포함 1~1000자)", example = "성수동 카페 줄이 이제 짧아졌어요")
        String content,

        @Schema(description = "수정 후 최종 이미지 URL 목록 (0~5개, 순서대로 노출). 기존 이미지 목록을 전체 교체하며, "
                + "유지할 기존 이미지도 함께 보내야 합니다.")
        List<String> imageUrls
) {
}