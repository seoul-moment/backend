package com.momentseoul.momentseoul.zone.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ZoneError implements ErrorCode {

    MISSING_LOCATION_HEADER("위치 헤더(X-Latitude, X-Longitude)는 필수입니다.", HttpStatus.BAD_REQUEST, "Z_001"),
    INVALID_COORDINATE("유효하지 않은 위도 또는 경도 값입니다.", HttpStatus.BAD_REQUEST, "Z_002"),
    OUT_OF_SERVICE_AREA("서울시 서비스 지역 밖에서는 이용할 수 없습니다.", HttpStatus.FORBIDDEN, "Z_003");

    private final String message;
    private final HttpStatus status;
    private final String code;
}
