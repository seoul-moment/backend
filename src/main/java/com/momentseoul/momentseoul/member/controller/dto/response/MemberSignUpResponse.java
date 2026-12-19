package com.momentseoul.momentseoul.member.controller.dto.response;

public record MemberSignUpResponse(
        Long memberId
) {

    public static MemberSignUpResponse of(Long memberId) {
        return new MemberSignUpResponse(memberId);
    }
}
