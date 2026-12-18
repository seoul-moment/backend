package com.momentseoul.momentseoul.post.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;

public record PostCreateRequest(
        @Schema(description = "게시글 본문 (공백 포함 1~1000자)", example = "성수동 카페 줄이 엄청 길어요")
        String content,

        @Schema(description = "이미지 업로드 API로 받은 이미지 URL 목록 (0~5개, 순서대로 노출)")
        List<String> imageUrls
) {
}