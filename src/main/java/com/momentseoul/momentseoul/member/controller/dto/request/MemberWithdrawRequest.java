package com.momentseoul.momentseoul.member.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record MemberWithdrawRequest(
        @Schema(description = "현재 비밀번호", example = "password1234")
        String password
) {
}
