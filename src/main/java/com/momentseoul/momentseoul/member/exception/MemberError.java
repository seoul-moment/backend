package com.momentseoul.momentseoul.member.exception;

import com.momentseoul.momentseoul.global.error.ErrorCode;
import lombok.Getter;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;

@Getter
@RequiredArgsConstructor
public enum MemberError implements ErrorCode {

    INVALID_EMAIL("이메일 형식이 올바르지 않습니다.", HttpStatus.BAD_REQUEST, "M_001"),
    DUPLICATE_EMAIL("이미 사용 중인 이메일입니다.", HttpStatus.BAD_REQUEST, "M_002"),
    INVALID_NICKNAME("닉네임은 공백 없이 2자 이상 10자 이하로 입력해야 합니다.", HttpStatus.BAD_REQUEST, "M_003"),
    DUPLICATE_NICKNAME("이미 사용 중인 닉네임입니다.", HttpStatus.BAD_REQUEST, "M_004"),
    INVALID_PASSWORD("비밀번호는 최소 8자 이상이어야 합니다.", HttpStatus.BAD_REQUEST, "M_005"),
    SAME_AS_CURRENT_PASSWORD("새 비밀번호는 현재 비밀번호와 같을 수 없습니다.", HttpStatus.BAD_REQUEST, "M_006"),
    PASSWORD_MISMATCH("비밀번호가 일치하지 않습니다.", HttpStatus.BAD_REQUEST, "M_007"),
    NOT_FOUND("회원을 찾을 수 없습니다.", HttpStatus.NOT_FOUND, "M_008"),
    INACTIVE_MEMBER("이미 탈퇴한 회원입니다.", HttpStatus.BAD_REQUEST, "M_009"),
    INVALID_MEMBER_INFO("필수 회원 정보가 올바르지 않습니다.", HttpStatus.BAD_REQUEST, "M_010"),
    INVALID_CREDENTIALS("이메일 또는 비밀번호가 올바르지 않습니다.", HttpStatus.BAD_REQUEST, "M_011");

    private final String message;
    private final HttpStatus status;
    private final String code;
}
