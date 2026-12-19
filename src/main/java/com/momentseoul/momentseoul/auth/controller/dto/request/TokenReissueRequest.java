package com.momentseoul.momentseoul.auth.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record TokenReissueRequest(
        @Schema(description = "로그인 또는 이전 재발급 시 발급받은 Refresh Token")
        String refreshToken
) {
}
