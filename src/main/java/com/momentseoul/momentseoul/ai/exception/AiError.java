package com.momentseoul.momentseoul.ai.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum AiError implements ErrorCode {

    INVALID_QUESTION("질문은 공백 포함 1자 이상 200자 이하로 입력해야 합니다.", HttpStatus.BAD_REQUEST, "AI_001"),
    DAILY_LIMIT_EXCEEDED("오늘 질문할 수 있는 횟수를 모두 사용했습니다.", HttpStatus.TOO_MANY_REQUESTS, "AI_002"),
    ANSWER_UNAVAILABLE("지금은 답변을 만들 수 없습니다. 잠시 후 다시 시도해주세요.", HttpStatus.SERVICE_UNAVAILABLE, "AI_003");

    private final String message;
    private final HttpStatus status;
    private final String code;
}