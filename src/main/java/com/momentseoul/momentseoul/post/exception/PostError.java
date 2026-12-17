package com.momentseoul.momentseoul.post.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum PostError implements ErrorCode {

    INVALID_CONTENT("게시글 본문은 공백 포함 1자 이상 1000자 이하로 입력해야 합니다.", HttpStatus.BAD_REQUEST, "P_001"),
    INVALID_IMAGE_COUNT("게시글 이미지는 최대 5개까지 첨부할 수 있습니다.", HttpStatus.BAD_REQUEST, "P_002"),
    NOT_FOUND("게시글을 찾을 수 없습니다.", HttpStatus.NOT_FOUND, "P_003"),
    NOT_POST_OWNER("게시글 작성자만 수정 및 삭제할 수 있습니다.", HttpStatus.FORBIDDEN, "P_004"),
    ZONE_MISMATCH("현재 위치의 Zone에 속한 게시글이 아닙니다.", HttpStatus.FORBIDDEN, "P_005"),
    WRITE_COOLDOWN("같은 Zone에는 마지막 작성 후 24시간이 지나야 다시 작성할 수 있습니다.", HttpStatus.TOO_MANY_REQUESTS, "P_006"),
    INVALID_POST_INFO("필수 게시글 정보가 올바르지 않습니다.", HttpStatus.BAD_REQUEST, "P_007");

    private final String message;
    private final HttpStatus status;
    private final String code;
}