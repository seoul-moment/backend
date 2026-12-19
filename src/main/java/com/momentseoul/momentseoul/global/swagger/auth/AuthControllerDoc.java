package com.momentseoul.momentseoul.global.swagger.auth;

import com.momentseoul.momentseoul.auth.controller.dto.request.LoginRequest;
import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.member.exception.MemberError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;

@Tag(name = "Authentication", description = "🔐 인증 API - 로그인, 로그아웃, 토큰 재발급 API")
public interface AuthControllerDoc {

    @Operation(
            summary = "로그인",
            description = "이메일과 비밀번호를 검증해 Access Token(30분)과 Refresh Token(14일)을 발급합니다. "
                    + "Refresh Token은 회원당 1개만 저장되며, 다시 로그인하면 이전 Refresh Token은 무효가 됩니다. "
                    + "이메일 없음·비밀번호 불일치·탈퇴 회원은 모두 동일한 인증 실패 에러를 반환합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "로그인 성공")
    @ApiErrorCodes(
            member = {MemberError.INVALID_CREDENTIALS},
            common = {CommonError.INVALID_REQUEST}
    )
    com.momentseoul.momentseoul.global.response.ApiResponse<LoginResponse> login(LoginRequest request);
}
