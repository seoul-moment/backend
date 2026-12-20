package com.momentseoul.momentseoul.member.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record PasswordChangeRequest(
        @Schema(description = "현재 비밀번호", example = "password1234")
        String currentPassword,

        @Schema(description = "새 비밀번호 (최소 8자 이상, 현재 비밀번호와 달라야 함)", example = "newPassword1234")
        String newPassword
) {
}
