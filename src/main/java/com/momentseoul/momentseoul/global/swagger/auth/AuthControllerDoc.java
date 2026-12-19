package com.momentseoul.momentseoul.global.swagger.auth;

import com.momentseoul.momentseoul.auth.controller.dto.request.LoginRequest;
import com.momentseoul.momentseoul.auth.controller.dto.request.TokenReissueRequest;
import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.auth.controller.dto.response.TokenReissueResponse;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.global.swagger.ApiErrorCodes;
import com.momentseoul.momentseoul.member.exception.MemberError;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.Parameter;
import io.swagger.v3.oas.annotations.responses.ApiResponse;
import io.swagger.v3.oas.annotations.security.SecurityRequirements;
import io.swagger.v3.oas.annotations.tags.Tag;
import org.springframework.security.oauth2.jwt.Jwt;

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

    @Operation(
            summary = "토큰 재발급",
            description = "Refresh Token을 검증하고 Redis에 저장된 값과 일치하면 새 Access Token과 새 Refresh Token을 함께 발급합니다 (Refresh Token Rotation). "
                    + "이전 Refresh Token은 즉시 폐기되며, 만료·위조·불일치·이미 사용된 Refresh Token은 401을 반환합니다. "
                    + "401을 받으면 다시 로그인해야 합니다."
    )
    @SecurityRequirements
    @ApiResponse(responseCode = "200", description = "토큰 재발급 성공")
    @ApiErrorCodes(common = {CommonError.UNAUTHORIZED, CommonError.INVALID_REQUEST})
    com.momentseoul.momentseoul.global.response.ApiResponse<TokenReissueResponse> reissue(TokenReissueRequest request);

    @Operation(
            summary = "로그아웃",
            description = "Redis에 저장된 Refresh Token을 삭제하고, 요청에 사용한 Access Token을 남은 만료 시간만큼 블랙리스트에 등록합니다. "
                    + "로그아웃 이후 같은 Access Token으로 요청하면 401을 반환합니다."
    )
    @ApiResponse(responseCode = "200", description = "로그아웃 성공")
    @ApiErrorCodes(common = {CommonError.UNAUTHORIZED})
    com.momentseoul.momentseoul.global.response.ApiResponse<Void> logout(@Parameter(hidden = true) Jwt jwt);
}
