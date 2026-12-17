package com.momentseoul.momentseoul.global.swagger.member;

import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.member.controller.dto.response.DuplicateCheckResponse;
import com.momentseoul.momentseoul.member.exception.MemberError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Members", description = "👤 회원 API - 회원가입, 중복 확인, 내 정보 조회·수정, 탈퇴 API")
public interface MemberControllerDoc {

    @Operation(
            summary = "이메일 중복 확인",
            description = "이메일 형식을 검증하고 사용 가능 여부를 반환합니다. 이미 사용 중인 경우에도 200 OK와 available: false를 반환합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "이메일 중복 확인 성공")
    @ApiErrorCodes(
            member = {MemberError.INVALID_EMAIL},
            common = {CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<DuplicateCheckResponse> checkEmail(
            @Parameter(description = "확인할 이메일", example = "user@example.com", required = true)
            String email
    );

    @Operation(
            summary = "닉네임 중복 확인",
            description = "닉네임 형식(2~10자, 공백 불가)을 검증하고 사용 가능 여부를 반환합니다. 로그인 상태에서 본인 현재 닉네임을 조회하면 available: true를 반환합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "닉네임 중복 확인 성공")
    @ApiErrorCodes(
            member = {MemberError.INVALID_NICKNAME},
            common = {CommonError.INVALID_REQUEST, CommonError.UNAUTHORIZED}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<DuplicateCheckResponse> checkNickname(
            @Parameter(hidden = true)
            Long memberId,
            @Parameter(description = "확인할 닉네임 (2~10자, 공백 불가)", example = "모먼트서울", required = true)
            String nickname
    );
}
