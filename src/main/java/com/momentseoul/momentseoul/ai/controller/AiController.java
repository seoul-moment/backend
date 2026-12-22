package com.momentseoul.momentseoul.ai.controller;

import com.momentseoul.momentseoul.ai.controller.dto.request.AiQuestionRequest;
import com.momentseoul.momentseoul.ai.controller.dto.response.AiQuestionResponse;
import com.momentseoul.momentseoul.ai.service.AiQuestionService;
import com.momentseoul.momentseoul.auth.util.LoginMemberId;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.global.swagger.ai.AiControllerDoc;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentZone;
import lombok.RequiredArgsConstructor;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/v1/ai")
@RequiredArgsConstructor
public class AiController implements AiControllerDoc {

    private final AiQuestionService aiQuestionService;

    @Override
    @PostMapping("/questions")
    public ApiResponse<AiQuestionResponse> askQuestion(
            @LoginMemberId Long memberId,
            @CurrentZone Zone zone,
            @RequestBody AiQuestionRequest request
    ) {
        return ApiResponse.success(aiQuestionService.ask(memberId, zone, request.question()));
    }
}