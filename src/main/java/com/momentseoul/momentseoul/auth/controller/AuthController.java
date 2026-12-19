package com.momentseoul.momentseoul.auth.controller;

import com.momentseoul.momentseoul.auth.controller.dto.request.LoginRequest;
import com.momentseoul.momentseoul.auth.controller.dto.request.TokenReissueRequest;
import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.auth.controller.dto.response.TokenReissueResponse;
import com.momentseoul.momentseoul.auth.service.AuthService;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.auth.AuthControllerDoc;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/auth", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class AuthController implements AuthControllerDoc {

    private final AuthService authService;
    private final JwtTokenProvider jwtTokenProvider;

    @Override
    @PostMapping("/login")
    public ApiResponse<LoginResponse> login(@RequestBody LoginRequest request) {
        return ApiResponse.success(authService.login(request.email(), request.password()));
    }

    @Override
    @PostMapping("/reissue")
    public ApiResponse<TokenReissueResponse> reissue(@RequestBody TokenReissueRequest request) {
        return ApiResponse.success(authService.reissue(request.refreshToken()));
    }

    @Override
    @PostMapping("/logout")
    public ApiResponse<Void> logout(@AuthenticationPrincipal Jwt jwt) {
        authService.logout(
                jwtTokenProvider.extractMemberId(jwt),
                jwt.getId(),
                jwtTokenProvider.getRemainingValidity(jwt)
        );
        return ApiResponse.success();
    }
}
