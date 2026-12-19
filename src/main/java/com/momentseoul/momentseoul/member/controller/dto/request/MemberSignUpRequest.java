package com.momentseoul.momentseoul.member.controller.dto.request;

import com.momentseoul.momentseoul.member.domain.Gender;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record MemberSignUpRequest(
        @Schema(description = "이메일", example = "user@example.com")
        String email,

        @Schema(description = "닉네임 (공백 없이 2~10자)", example = "모먼트서울")
        String nickname,

        @Schema(description = "비밀번호 (최소 8자 이상)", example = "password1234")
        String password,

        @Schema(description = "생년월일 (YYYY-MM-DD)", example = "1998-05-10")
        LocalDate birthDate,

        @Schema(description = "성별 (MALE, FEMALE)", example = "MALE")
        Gender gender,

        @Schema(
                description = "등록 동네 Zone ID (서울 비거주 시 null)",
                example = "1",
                requiredMode = Schema.RequiredMode.NOT_REQUIRED
        )
        Long zoneId
) {
}
