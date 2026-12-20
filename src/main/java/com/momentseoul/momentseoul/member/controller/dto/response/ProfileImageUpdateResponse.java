package com.momentseoul.momentseoul.member.controller.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record ProfileImageUpdateResponse(
        @Schema(
                description = "변경된 프로필 이미지 URL",
                example = "https://images.momentseoul.site/moment-seoul-images/550e8400-e29b-41d4-a716-446655440000.jpg"
        )
        String profileImageUrl
) {

    public static ProfileImageUpdateResponse of(String profileImageUrl) {
        return new ProfileImageUpdateResponse(profileImageUrl);
    }
}
