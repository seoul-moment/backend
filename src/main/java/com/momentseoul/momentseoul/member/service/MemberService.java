package com.momentseoul.momentseoul.member.service;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import java.time.LocalDate;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class MemberService {

    private final MemberMapper memberMapper;
    private final PasswordEncoder passwordEncoder;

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

    @Transactional
    public Long signUp(
            String email,
            String nickname,
            String rawPassword,
            LocalDate birthDate,
            Gender gender,
            Long zoneId,
            CurrentLocation location
    ) {
        Member.validateEmail(email);
        Member.validateNickname(nickname);
        Member.validatePassword(rawPassword);
        Member.validateBirthDate(birthDate);
        Member.validateGender(gender);

        if (zoneId != null) {
            verifySelectedZone(zoneId, location);
        }

        if (memberMapper.existsByEmail(email)) {
            throw new CoreException(MemberError.DUPLICATE_EMAIL);
        }
        if (memberMapper.existsByNickname(nickname)) {
            throw new CoreException(MemberError.DUPLICATE_NICKNAME);
        }

        String encodedPassword = passwordEncoder.encode(rawPassword);
        Member member = Member.create(email, nickname, encodedPassword, birthDate, gender, zoneId);
        saveMember(member);
        return member.getMemberId();
    }

    @Transactional
    public void changeNickname(Long memberId, String nickname) {
        Member.validateNickname(nickname);

        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();

        if (memberMapper.existsByNicknameAndMemberIdNot(nickname, memberId)) {
            throw new CoreException(MemberError.DUPLICATE_NICKNAME);
        }

        member.changeNickname(nickname);
        updateMemberNickname(member);
    }

    private void verifySelectedZone(Long zoneId, CurrentLocation location) {
        Zone currentZone = (location == null ? CurrentLocation.empty() : location).requireZone();
        if (!currentZone.getZoneId().equals(zoneId)) {
            throw new CoreException(MemberError.INVALID_MEMBER_INFO);
        }
    }

    private void saveMember(Member member) {
        try {
            memberMapper.save(member);
        } catch (DuplicateKeyException e) {
            String message = e.getMostSpecificCause().getMessage();
            if (message != null && message.contains("uk_member_email")) {
                throw new CoreException(MemberError.DUPLICATE_EMAIL);
            }
            if (message != null && message.contains("uk_member_nickname")) {
                throw new CoreException(MemberError.DUPLICATE_NICKNAME);
            }
            throw e;
        }
    }

    private void updateMemberNickname(Member member) {
        try {
            memberMapper.updateNickname(member);
        } catch (DuplicateKeyException e) {
            String message = e.getMostSpecificCause().getMessage();
            if (message != null && message.contains("uk_member_nickname")) {
                throw new CoreException(MemberError.DUPLICATE_NICKNAME);
            }
            throw e;
        }
    }
}
