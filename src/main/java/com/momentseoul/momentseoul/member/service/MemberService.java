package com.momentseoul.momentseoul.member.service;

import com.momentseoul.momentseoul.auth.infrastructure.AccessTokenBlacklistRepository;
import com.momentseoul.momentseoul.auth.infrastructure.RefreshTokenRepository;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.util.ImageUrlValidator;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberProfileResponse;
import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.infrastructure.ZoneChangeCooldownRepository;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.postlike.mapper.PostLikeMapper;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.mapper.ZoneMapper;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.util.Map;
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
    private final ZoneMapper zoneMapper;
    private final PostLikeMapper postLikeMapper;
    private final PasswordEncoder passwordEncoder;
    private final RefreshTokenRepository refreshTokenRepository;
    private final AccessTokenBlacklistRepository accessTokenBlacklistRepository;
    private final ImageUrlValidator imageUrlValidator;
    private final ZoneChangeCooldownRepository zoneChangeCooldownRepository;
    private final Clock clock;

    public MemberProfileResponse getProfile(Long memberId) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();

        String zoneName = findZoneName(member.getZoneId());
        return MemberProfileResponse.of(member, zoneName);
    }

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

    @Transactional
    public void changePassword(
            Long memberId,
            String currentPassword,
            String newPassword,
            String accessTokenJti,
            Duration accessTokenRemainingValidity
    ) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();

        if (currentPassword == null || currentPassword.isEmpty()
                || !passwordEncoder.matches(currentPassword, member.getPassword())) {
            throw new CoreException(MemberError.PASSWORD_MISMATCH);
        }

        Member.validatePassword(newPassword);
        if (newPassword.equals(currentPassword) || passwordEncoder.matches(newPassword, member.getPassword())) {
            throw new CoreException(MemberError.SAME_AS_CURRENT_PASSWORD);
        }

        String encodedNewPassword = passwordEncoder.encode(newPassword);
        member.changePassword(encodedNewPassword);
        if (memberMapper.updatePassword(member) == 0) {
            throw new CoreException(MemberError.INACTIVE_MEMBER);
        }

        refreshTokenRepository.deleteByMemberId(memberId);
        accessTokenBlacklistRepository.blacklist(accessTokenJti, accessTokenRemainingValidity);
    }

    @Transactional
    public String changeProfileImage(Long memberId, String profileImageUrl) {
        if (profileImageUrl != null) {
            imageUrlValidator.validate(profileImageUrl);
        }

        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));

        member.changeProfileImage(profileImageUrl);
        memberMapper.updateProfileImage(member);
        return member.getProfileImageUrl();
    }

    @Transactional
    public void changeZone(Long memberId, Zone currentZone) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));

        member.changeZone(currentZone.getZoneId());
        updateZoneWithCooldown(member);
    }

    @Transactional
    public void clearZone(Long memberId) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));

        member.clearZone();
        updateZoneWithCooldown(member);
    }

    @Transactional
    public void withdraw(
            Long memberId,
            String rawPassword,
            String accessTokenJti,
            Duration accessTokenRemainingValidity
    ) {
        Member member = memberMapper.findById(memberId)
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        member.validateActive();
        verifyPassword(rawPassword, member.getPassword());

        member.withdraw();
        if (memberMapper.updateWithdrawal(member) == 0) {
            throw new CoreException(MemberError.INACTIVE_MEMBER);
        }
        postLikeMapper.deleteAllByMemberId(memberId);

        refreshTokenRepository.deleteByMemberId(memberId);
        accessTokenBlacklistRepository.blacklist(accessTokenJti, accessTokenRemainingValidity);
    }

    private void updateZoneWithCooldown(Member member) {
        Long memberId = member.getMemberId();
        acquireZoneChangeCooldown(memberId);
        if (memberMapper.updateZone(member) == 0) {
            zoneChangeCooldownRepository.deleteByMemberId(memberId);
            throw new CoreException(MemberError.INACTIVE_MEMBER);
        }
    }

    private void acquireZoneChangeCooldown(Long memberId) {
        Duration cooldown = Duration.ofDays(30);
        OffsetDateTime availableAt = OffsetDateTime.now(clock).plus(cooldown);
        if (!zoneChangeCooldownRepository.saveIfAbsent(memberId, availableAt, cooldown)) {
            OffsetDateTime cooldownEndsAt = zoneChangeCooldownRepository.findAvailableAt(memberId)
                    .orElse(availableAt);
            throw new CoreException(MemberError.ZONE_CHANGE_COOLDOWN, Map.of("availableAt", cooldownEndsAt));
        }
    }

    private void verifyPassword(String rawPassword, String encodedPassword) {
        if (rawPassword == null || rawPassword.isBlank() || !passwordEncoder.matches(rawPassword, encodedPassword)) {
            throw new CoreException(MemberError.PASSWORD_MISMATCH);
        }
    }

    private String findZoneName(Long zoneId) {
        if (zoneId == null) {
            return null;
        }
        return zoneMapper.findById(zoneId)
                .map(Zone::getZoneName)
                .orElse(null);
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
