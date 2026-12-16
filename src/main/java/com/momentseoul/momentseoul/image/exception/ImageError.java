package com.momentseoul.momentseoul.image.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum ImageError implements ErrorCode {

    EMPTY_FILE("업로드할 이미지 파일이 비어 있습니다.", HttpStatus.BAD_REQUEST, "I_001"),
    FILE_SIZE_EXCEEDED("이미지 크기는 10MB를 초과할 수 없습니다.", HttpStatus.BAD_REQUEST, "I_002"),
    UNSUPPORTED_FORMAT("지원하지 않는 이미지 형식입니다. (jpg, png, webp만 가능)", HttpStatus.BAD_REQUEST, "I_003"),
    UPLOAD_FAILED("이미지 업로드에 실패했습니다.", HttpStatus.INTERNAL_SERVER_ERROR, "I_004"),
    INVALID_IMAGE_URL("유효하지 않은 이미지 URL입니다.", HttpStatus.BAD_REQUEST, "I_005");

    private final String message;
    private final HttpStatus status;
    private final String code;
}
