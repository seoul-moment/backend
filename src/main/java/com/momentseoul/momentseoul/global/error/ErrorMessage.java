package com.momentseoul.momentseoul.global.error;

import lombok.EqualsAndHashCode;
import lombok.Getter;
import lombok.ToString;

@Getter
@EqualsAndHashCode
@ToString
public final class ErrorMessage {

    private final String code;
    private final String message;
    private final Object data;

    private ErrorMessage(String code, String message, Object data) {
        this.code = code;
        this.message = message;
        this.data = data;
    }

    public ErrorMessage(ErrorCode errorCode) {
        this(errorCode, null);
    }

    public ErrorMessage(ErrorCode errorCode, Object data) {
        this(errorCode.getCode(), errorCode.getMessage(), data);
    }
}
