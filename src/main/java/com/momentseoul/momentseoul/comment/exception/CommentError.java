package com.momentseoul.momentseoul.comment.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum CommentError implements ErrorCode {

    INVALID_CONTENT("댓글은 공백 포함 1자 이상 500자 이하로 입력해야 합니다.", HttpStatus.BAD_REQUEST, "C_001"),
    NOT_FOUND("댓글을 찾을 수 없습니다.", HttpStatus.NOT_FOUND, "C_002"),
    NOT_COMMENT_OWNER("댓글 작성자만 수정 및 삭제할 수 있습니다.", HttpStatus.FORBIDDEN, "C_003"),
    INVALID_PARENT_COMMENT("원 댓글이 해당 게시글에 속하지 않습니다.", HttpStatus.BAD_REQUEST, "C_004");

    private final String message;
    private final HttpStatus status;
    private final String code;
}