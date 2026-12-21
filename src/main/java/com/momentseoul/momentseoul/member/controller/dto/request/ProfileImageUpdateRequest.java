package com.momentseoul.momentseoul.member.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProfileImageUpdateRequest(
        @Schema(
                description = "업로드된 프로필 이미지 URL (null 전달 시 기본 이미지로 복귀)",
                example = "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg",
                nullable = true,
                requiredMode = Schema.RequiredMode.NOT_REQUIRED
        )
        String profileImageUrl
) {
}
