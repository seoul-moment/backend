package com.momentseoul.momentseoul.auth.controller.dto.response;

import io.swagger.v3.oas.annotations.media.Schema;

public record LoginResponse(
        @Schema(description = "Access Token (유효기간 30분)")
        String accessToken,

        @Schema(description = "Refresh Token (유효기간 14일)")
        String refreshToken
) {
}
