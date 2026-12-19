package com.momentseoul.momentseoul.member.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.member.MemberControllerDoc;
import com.momentseoul.momentseoul.member.controller.dto.request.MemberSignUpRequest;
import com.momentseoul.momentseoul.member.controller.dto.response.DuplicateCheckResponse;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberSignUpResponse;
import com.momentseoul.momentseoul.member.service.MemberService;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestHeader;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/members", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class MemberController implements MemberControllerDoc {

    private final MemberService memberService;

    @Override
    @PostMapping
    public ApiResponse<MemberSignUpResponse> signUp(
            @RequestHeader(value = "X-Latitude", required = false) String latitudeHeader,
            @RequestHeader(value = "X-Longitude", required = false) String longitudeHeader,
            @RequestBody MemberSignUpRequest request
    ) {
        Double latitude = null;
        Double longitude = null;
        if (request.zoneId() != null) {
            if (latitudeHeader == null || latitudeHeader.isBlank()
                    || longitudeHeader == null || longitudeHeader.isBlank()) {
                throw new CoreException(ZoneError.MISSING_LOCATION_HEADER);
            }
            latitude = parseCoordinate(latitudeHeader);
            longitude = parseCoordinate(longitudeHeader);
        }

        Long memberId = memberService.signUp(
                request.email(),
                request.nickname(),
                request.password(),
                request.birthDate(),
                request.gender(),
                request.zoneId(),
                latitude,
                longitude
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

    private double parseCoordinate(String rawValue) {
        try {
            return Double.parseDouble(rawValue.trim());
        } catch (NumberFormatException e) {
            throw new CoreException(ZoneError.INVALID_COORDINATE);
        }
    }
}
