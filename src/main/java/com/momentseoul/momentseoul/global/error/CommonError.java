package com.momentseoul.momentseoul.global.error;

import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CommonError implements ErrorCode {

    INTERNAL_ERROR("알 수 없는 오류가 발생했습니다. 잠시 후 다시 시도해주세요.", HttpStatus.INTERNAL_SERVER_ERROR, "G_001"),
    INVALID_REQUEST("요청이 올바르지 않습니다.", HttpStatus.BAD_REQUEST, "G_002"),
    NOT_FOUND_DATA("해당 데이터를 찾을 수 없습니다.", HttpStatus.NOT_FOUND, "G_003"),
    UNAUTHORIZED("인증이 필요합니다.", HttpStatus.UNAUTHORIZED, "G_004"),
    FORBIDDEN("접근 권한이 없습니다.", HttpStatus.FORBIDDEN, "G_005");

    private final String message;
    private final HttpStatus status;
    private final String code;
}
