package com.momentseoul.momentseoul.member.controller;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.member.MemberControllerDoc;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberSignUpRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberWithdrawRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.NicknameChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.PasswordChangeRequest;
import com.momentseoul.momentseoul.member.controller.dto.request.ProfileImageUpdateRequest;
import com.momentseoul.momentseoul.member.controller.dto.response.DuplicateCheckResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberProfileResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberSignUpResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.ProfileImageUpdateResponse;
import com.momentseoul.momentseoul.member.service.MemberService;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.security.core.annotation.AuthenticationPrincipal;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.web.bind.annotation.DeleteMapping;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PatchMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/members", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class MemberController implements MemberControllerDoc {

    private final MemberService memberService;
    private final JwtTokenProvider jwtTokenProvider;

    @Override
    @PostMapping
    public ApiResponse<MemberSignUpResponse> signUp(
            @CurrentZone(required = false, headerRequired = false) CurrentLocation location,
            @RequestBody MemberSignUpRequest request
    ) {
        Long memberId = memberService.signUp(
                request.email(),
                request.nickname(),
                request.password(),
                request.birthDate(),
                request.gender(),
                request.zoneId(),
                location
        );
        return ApiResponse.success(MemberSignUpResponse.of(memberId));
    }

    @Override
    @GetMapping("/check-email")
    public ApiResponse<DuplicateCheckResponse> checkEmail(@RequestParam String email) {
        boolean available = memberService.isEmailAvailable(email);
        return ApiResponse.success(new DuplicateCheckResponse(available));
    }

    @Override
    @GetMapping("/check-nickname")
    public ApiResponse<DuplicateCheckResponse> checkNickname(
            @LoginMemberId Long memberId,
            @RequestParam String nickname
    ) {
        boolean available = memberService.isNicknameAvailable(nickname, memberId);
        return ApiResponse.success(new DuplicateCheckResponse(available));
    }

    @Override
    @GetMapping("/me")
    public ApiResponse<MemberProfileResponse> getMyProfile(@LoginMemberId Long memberId) {
        return ApiResponse.success(memberService.getProfile(memberId));
    }

    @Override
    @PatchMapping("/me/nickname")
    public ApiResponse<Void> changeNickname(
            @LoginMemberId Long memberId,
            @RequestBody NicknameChangeRequest request
    ) {
        memberService.changeNickname(memberId, request.nickname());
        return ApiResponse.success();
    }

    @Override
    @PatchMapping("/me/password")
    public ApiResponse<Void> changePassword(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody PasswordChangeRequest request
    ) {
        memberService.changePassword(
                jwtTokenProvider.extractMemberId(jwt),
                request.currentPassword(),
                request.newPassword(),
                jwt.getId(),
                jwtTokenProvider.getRemainingValidity(jwt)
        );
        return ApiResponse.success();
    }

    @Override
    @PatchMapping("/me/profile-image")
    public ApiResponse<ProfileImageUpdateResponse> updateProfileImage(
            @LoginMemberId Long memberId,
            @RequestBody ProfileImageUpdateRequest request
    ) {
        String updatedProfileImageUrl = memberService.changeProfileImage(memberId, request.profileImageUrl());
        return ApiResponse.success(ProfileImageUpdateResponse.of(updatedProfileImageUrl));
    }

    @Override
    @PatchMapping("/me/zone")
    public ApiResponse<Void> changeZone(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone
    ) {
        memberService.changeZone(memberId, zone);
        return ApiResponse.success();
    }

    @Override
    @DeleteMapping("/me/zone")
    public ApiResponse<Void> clearZone(@LoginMemberId Long memberId) {
        memberService.clearZone(memberId);
        return ApiResponse.success();
    }

    @Override
    @DeleteMapping("/me")
    public ApiResponse<Void> withdraw(
            @AuthenticationPrincipal Jwt jwt,
            @RequestBody MemberWithdrawRequest request
    ) {
        memberService.withdraw(
                jwtTokenProvider.extractMemberId(jwt),
                request.password(),
                jwt.getId(),
                jwtTokenProvider.getRemainingValidity(jwt)
        );
        return ApiResponse.success();
    }
}
