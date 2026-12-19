package com.momentseoul.momentseoul.auth.controller.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenReissueResponse(
        @Schema(description = "새 Access Token (유효기간 30분)")
        String accessToken,

        @Schema(description = "새 Refresh Token (유효기간 14일, 이전 Refresh Token은 폐기)")
        String refreshToken
) {
}
