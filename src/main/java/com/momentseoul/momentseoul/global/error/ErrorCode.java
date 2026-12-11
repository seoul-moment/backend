package com.momentseoul.momentseoul.global.error;

import org.springframework.http.HttpStatus;

public interface ErrorCode {

    String getMessage();

    HttpStatus getStatus();

    String getCode();
}
