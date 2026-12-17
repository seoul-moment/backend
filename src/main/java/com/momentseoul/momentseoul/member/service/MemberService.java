package com.momentseoul.momentseoul.member.service;

import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberMapper memberMapper;

    public boolean isEmailAvailable(String email) {
        Member.validateEmail(email);
        return !memberMapper.existsByEmail(email);
    }

    public boolean isNicknameAvailable(String nickname, Long loginMemberId) {
        Member.validateNickname(nickname);
        if (loginMemberId == null) {
            return !memberMapper.existsByNickname(nickname);
        }
        return !memberMapper.existsByNicknameAndMemberIdNot(nickname, loginMemberId);
    }
}
