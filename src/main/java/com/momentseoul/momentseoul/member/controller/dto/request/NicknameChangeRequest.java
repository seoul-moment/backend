package com.momentseoul.momentseoul.member.controller.dto.request;

import io.swagger.v3.oas.annotations.media.Schema;

public record NicknameChangeRequest(
        @Schema(description = "변경할 닉네임 (공백 없이 2~10자)", example = "모먼트서울")
        String nickname
) {
}
