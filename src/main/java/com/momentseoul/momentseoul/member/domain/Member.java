package com.momentseoul.momentseoul.member.domain;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.exception.MemberError;
import java.time.LocalDate;
import java.time.LocalDateTime;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class Member {

    private Long memberId;
    private String email;
    private String nickname;
    private String password;
    private String profileImageUrl;
    private LocalDate birthDate;
    private Gender gender;
    private Long zoneId;
    private MemberStatus status;
    private LocalDateTime createdAt;
    private LocalDateTime updatedAt;
    private LocalDateTime deletedAt;

    public static Member create(
            String email,
            String nickname,
            String password,
            LocalDate birthDate,
            Gender gender,
            Long zoneId
    ) {
        validateEmail(email);
        validateNickname(nickname);
        validateEncodedPassword(password);
        validateBirthDate(birthDate);
        validateGender(gender);

        Member member = new Member();
        member.email = email;
        member.nickname = nickname;
        member.password = password;
        member.profileImageUrl = "/images/default-profile.png";
        member.birthDate = birthDate;
        member.gender = gender;
        member.zoneId = zoneId;
        member.status = MemberStatus.ACTIVE;

        LocalDateTime now = LocalDateTime.now();
        member.createdAt = now;
        member.updatedAt = now;
        return member;
    }

    public boolean isActive() {
        return this.status == MemberStatus.ACTIVE;
    }

    public boolean isInactive() {
        return this.status == MemberStatus.INACTIVE;
    }

    public void changeNickname(String newNickname) {
        validateActive();
        validateNickname(newNickname);
        this.nickname = newNickname;
        this.updatedAt = LocalDateTime.now();
    }

    public void changePassword(String newPassword) {
        validateActive();
        validateEncodedPassword(newPassword);
        this.password = newPassword;
        this.updatedAt = LocalDateTime.now();
    }

    public void changeProfileImage(String newProfileImageUrl) {
        validateActive();
        this.profileImageUrl = (newProfileImageUrl == null || newProfileImageUrl.isBlank())
                ? "/images/default-profile.png"
                : newProfileImageUrl;
        this.updatedAt = LocalDateTime.now();
    }

    public void changeZone(Long newZoneId) {
        validateActive();
        if (newZoneId == null) {
            throw new CoreException(MemberError.INVALID_MEMBER_INFO);
        }
        if (newZoneId.equals(this.zoneId)) {
            throw new CoreException(MemberError.SAME_AS_CURRENT_ZONE);
        }
        this.zoneId = newZoneId;
        this.updatedAt = LocalDateTime.now();
    }

    public void clearZone() {
        validateActive();
        if (this.zoneId == null) {
            throw new CoreException(MemberError.ALREADY_NON_RESIDENT);
        }
        this.zoneId = null;
        this.updatedAt = LocalDateTime.now();
    }

    public void withdraw() {
        validateActive();
        if (this.memberId == null) {
            throw new CoreException(MemberError.INVALID_MEMBER_INFO);
        }
        String anonymized = "withdrawn_" + this.memberId;
        LocalDateTime now = LocalDateTime.now();
        this.email = anonymized;
        this.nickname = anonymized;
        this.status = MemberStatus.INACTIVE;
        this.deletedAt = now;
        this.updatedAt = now;
    }

    public ResidentType determineResidentType(Long currentZoneId) {
        if (this.zoneId != null && this.zoneId.equals(currentZoneId)) {
            return ResidentType.RESIDENT;
        }
        return ResidentType.VISITOR;
    }

    public String getDisplayNickname() {
        return isInactive() ? "탈퇴한 회원" : this.nickname;
    }

    public String getDisplayProfileImageUrl() {
        return isInactive() ? "/images/default-profile.png" : this.profileImageUrl;
    }

    public void validateActive() {
        if (isInactive()) {
            throw new CoreException(MemberError.INACTIVE_MEMBER);
        }
    }

    public static void validateEmail(String email) {
        if (email == null || !email.matches("^[A-Za-z0-9._%+-]+@[A-Za-z0-9.-]+\\.[A-Za-z]{2,}$")) {
            throw new CoreException(MemberError.INVALID_EMAIL);
        }
    }

    public static void validateNickname(String nickname) {
        if (nickname == null
                || nickname.length() < 2
                || nickname.length() > 10
                || nickname.matches(".*\\s.*")) {
            throw new CoreException(MemberError.INVALID_NICKNAME);
        }
    }

    public static void validatePassword(String rawPassword) {
        if (rawPassword == null || rawPassword.length() < 8) {
            throw new CoreException(MemberError.INVALID_PASSWORD);
        }
    }

    public static void validateBirthDate(LocalDate birthDate) {
        if (birthDate == null) {
            throw new CoreException(MemberError.INVALID_MEMBER_INFO);
        }
    }

    public static void validateGender(Gender gender) {
        if (gender == null) {
            throw new CoreException(MemberError.INVALID_MEMBER_INFO);
        }
    }

    private static void validateEncodedPassword(String password) {
        if (password == null || password.isBlank()) {
            throw new CoreException(MemberError.INVALID_PASSWORD);
        }
    }
}