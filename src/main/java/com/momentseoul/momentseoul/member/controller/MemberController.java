package com.momentseoul.momentseoul.member.controller;

import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.member.MemberControllerDoc;
import com.momentseoul.momentseoul.member.controller.dto.response.DuplicateCheckResponse;
import com.momentseoul.momentseoul.member.service.MemberService;
import lombok.RequiredArgsConstructor;
import org.springframework.http.MediaType;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping(value = "/api/v1/members", produces = MediaType.APPLICATION_JSON_VALUE)
@RequiredArgsConstructor
public class MemberController implements MemberControllerDoc {

    private final MemberService memberService;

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
}
