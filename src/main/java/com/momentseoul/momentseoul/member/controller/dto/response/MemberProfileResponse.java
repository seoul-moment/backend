package com.momentseoul.momentseoul.member.controller.dto.response;

import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.domain.Member;
import io.swagger.v3.oas.annotations.media.Schema;
import java.time.LocalDate;

public record MemberProfileResponse(
        @Schema(description = "회원 ID", example = "1")
        Long memberId,

        @Schema(description = "이메일", example = "user@example.com")
        String email,

        @Schema(description = "닉네임", example = "모먼트서울")
        String nickname,

        @Schema(description = "프로필 이미지 URL", example = "/images/default-profile.png")
        String profileImageUrl,

        @Schema(description = "생년월일 (YYYY-MM-DD)", example = "1998-05-10")
        LocalDate birthDate,

        @Schema(description = "성별 (MALE, FEMALE)", example = "MALE")
        Gender gender,

        @Schema(description = "등록 동네 이름 (서울 비거주 시 null)", example = "강남구", nullable = true)
        String zone
) {

    public static MemberProfileResponse of(Member member, String zoneName) {
        return new MemberProfileResponse(
                member.getMemberId(),
                member.getEmail(),
                member.getNickname(),
                member.getProfileImageUrl(),
                member.getBirthDate(),
                member.getGender(),
                zoneName
        );
    }
}
