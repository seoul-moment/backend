package com.momentseoul.momentseoul.member.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatCode;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.exception.MemberError;
import java.time.LocalDate;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.test.util.ReflectionTestUtils;

class MemberTest {

    @Test
    @DisplayName("필수 정보를 모두 입력해 회원을 생성하면 기본 프로필 이미지와 ACTIVE 상태로 초기화된다.")
    void create_validInput_createsActiveMemberWithDefaultProfileImage() {
        // given
        LocalDate birthDate = LocalDate.of(1998, 5, 10);

        // when
        Member member = Member.create("user@example.com", "모먼트유저", "$2a$10$encoded", birthDate, Gender.MALE, 1L);

        // then
        assertThat(member.getEmail()).isEqualTo("user@example.com");
        assertThat(member.getNickname()).isEqualTo("모먼트유저");
        assertThat(member.getPassword()).isEqualTo("$2a$10$encoded");
        assertThat(member.getProfileImageUrl()).isEqualTo("/images/default-profile.png");
        assertThat(member.getBirthDate()).isEqualTo(birthDate);
        assertThat(member.getGender()).isEqualTo(Gender.MALE);
        assertThat(member.getZoneId()).isEqualTo(1L);
        assertThat(member.getStatus()).isEqualTo(MemberStatus.ACTIVE);
        assertThat(member.isActive()).isTrue();
        assertThat(member.isInactive()).isFalse();
        assertThat(member.getCreatedAt()).isNotNull();
        assertThat(member.getUpdatedAt()).isNotNull();
        assertThat(member.getDeletedAt()).isNull();
    }

    @Test
    @DisplayName("서울 비거주 회원은 zoneId가 null인 상태로 정상 생성된다.")
    void create_nonSeoulResident_allowsNullZoneId() {
        // given & when
        Member member = Member.create("visitor@example.com", "방문객", "$2a$10$encoded", LocalDate.of(2000, 1, 1), Gender.FEMALE, null);

        // then
        assertThat(member.getZoneId()).isNull();
        assertThat(member.isActive()).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "plainaddress", "user@", "@domain.com", "user@domain"})
    @DisplayName("올바르지 않은 이메일 형식으로 회원을 생성하면 INVALID_EMAIL 예외가 발생한다.")
    void create_invalidEmail_throwsInvalidEmail(String invalidEmail) {
        // given & when & then
        assertThatThrownBy(() -> Member.create(invalidEmail, "모먼트유저", "$2a$10$encoded", LocalDate.of(1998, 5, 10), Gender.MALE, 1L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_EMAIL);
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "가", "열한글자닉네임입니다요", "공백 포함", "닉네임\t탭"})
    @DisplayName("닉네임이 2~10자 범위를 벗어나거나 공백을 포함하면 INVALID_NICKNAME 예외가 발생한다.")
    void create_invalidNickname_throwsInvalidNickname(String invalidNickname) {
        // given & when & then
        assertThatThrownBy(() -> Member.create("user@example.com", invalidNickname, "$2a$10$encoded", LocalDate.of(1998, 5, 10), Gender.MALE, 1L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_NICKNAME);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("인코딩된 비밀번호가 비어 있으면 회원 생성 시 INVALID_PASSWORD 예외가 발생한다.")
    void create_blankEncodedPassword_throwsInvalidPassword(String blankPassword) {
        // given & when & then
        assertThatThrownBy(() -> Member.create("user@example.com", "모먼트유저", blankPassword, LocalDate.of(1998, 5, 10), Gender.MALE, 1L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);
    }

    @Test
    @DisplayName("생년월일이 null이면 회원 생성 시 INVALID_MEMBER_INFO 예외가 발생한다.")
    void create_nullBirthDate_throwsInvalidMemberInfo() {
        // given & when & then
        assertThatThrownBy(() -> Member.create("user@example.com", "모먼트유저", "$2a$10$encoded", null, Gender.MALE, 1L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("성별이 null이면 회원 생성 시 INVALID_MEMBER_INFO 예외가 발생한다.")
    void create_nullGender_throwsInvalidMemberInfo() {
        // given & when & then
        assertThatThrownBy(() -> Member.create("user@example.com", "모먼트유저", "$2a$10$encoded", LocalDate.of(1998, 5, 10), null, 1L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("원본 비밀번호가 null이면 INVALID_PASSWORD 예외가 발생한다.")
    void validatePassword_null_throwsInvalidPassword() {
        // given & when & then
        assertThatThrownBy(() -> Member.validatePassword(null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);
    }

    @Test
    @DisplayName("원본 비밀번호가 8자 미만이면 INVALID_PASSWORD 예외가 발생한다.")
    void validatePassword_shorterThan8_throwsInvalidPassword() {
        // given
        String tooShort = "1234567";

        // when & then
        assertThatThrownBy(() -> Member.validatePassword(tooShort))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);
    }

    @Test
    @DisplayName("원본 비밀번호가 8자 이상이면 유효성 검증을 통과한다.")
    void validatePassword_8OrMoreCharacters_passes() {
        // given
        String valid = "12345678";

        // when & then
        assertThatCode(() -> Member.validatePassword(valid)).doesNotThrowAnyException();
    }

    @Test
    @DisplayName("활성 회원은 규칙에 맞는 새 닉네임으로 변경할 수 있다.")
    void changeNickname_validNickname_updatesNickname() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when
        member.changeNickname("새닉네임");

        // then
        assertThat(member.getNickname()).isEqualTo("새닉네임");
    }

    @ParameterizedTest
    @ValueSource(strings = {"가나", "열글자닉네임입니다요"})
    @DisplayName("활성 회원은 2~10자 경계값 닉네임으로 정상 변경할 수 있다.")
    void changeNickname_boundaryLengthNickname_updatesNickname(String validNickname) {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when
        member.changeNickname(validNickname);

        // then
        assertThat(member.getNickname()).isEqualTo(validNickname);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"가", "열한글자닉네임입니다요", "공백 닉네임", " 앞공백", "뒤공백 ", "탭\t포함"})
    @DisplayName("규칙에 맞지 않는 닉네임으로 변경하면 INVALID_NICKNAME 예외가 발생한다.")
    void changeNickname_invalidNickname_throwsInvalidNickname(String invalidNickname) {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when & then
        assertThatThrownBy(() -> member.changeNickname(invalidNickname))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_NICKNAME);
    }

    @Test
    @DisplayName("활성 회원은 새 비밀번호로 변경할 수 있다.")
    void changePassword_validPassword_updatesPassword() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when
        member.changePassword("$2a$10$newEncoded");

        // then
        assertThat(member.getPassword()).isEqualTo("$2a$10$newEncoded");
    }

    @Test
    @DisplayName("빈 비밀번호로 변경하면 INVALID_PASSWORD 예외가 발생한다.")
    void changePassword_blankPassword_throwsInvalidPassword() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when & then
        assertThatThrownBy(() -> member.changePassword(" "))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);
    }

    @Test
    @DisplayName("프로필 이미지를 새 URL로 변경할 수 있다.")
    void changeProfileImage_validUrl_updatesProfileImageUrl() {
        // given
        Member member = createPersistedMember(1L, 10L);
        String uploadedUrl = "https://cdn.momentseoul.com/profiles/1.png";

        // when
        member.changeProfileImage(uploadedUrl);

        // then
        assertThat(member.getProfileImageUrl()).isEqualTo(uploadedUrl);
    }

    @Test
    @DisplayName("프로필 이미지 변경 시 null을 전달하면 기본 프로필 이미지로 복귀한다.")
    void changeProfileImage_nullUrl_resetsToDefaultImage() {
        // given
        Member member = createPersistedMember(1L, 10L);
        member.changeProfileImage("https://cdn.momentseoul.com/profiles/1.png");

        // when
        member.changeProfileImage(null);

        // then
        assertThat(member.getProfileImageUrl()).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("등록 동네를 새 Zone ID로 변경할 수 있다.")
    void changeZone_validZoneId_updatesZoneId() {
        // given
        Member member = createPersistedMember(1L, null);

        // when
        member.changeZone(5L);

        // then
        assertThat(member.getZoneId()).isEqualTo(5L);
    }

    @Test
    @DisplayName("등록 동네 변경 시 null을 전달하면 INVALID_MEMBER_INFO 예외가 발생한다.")
    void changeZone_nullZoneId_throwsInvalidMemberInfo() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when & then
        assertThatThrownBy(() -> member.changeZone(null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("서울 비거주(zoneId가 null) 회원도 새 Zone ID로 등록 동네를 변경할 수 있다.")
    void changeZone_nonSeoulResident_updatesZoneId() {
        // given
        Member member = createPersistedMember(1L, null);

        // when
        member.changeZone(3L);

        // then
        assertThat(member.getZoneId()).isEqualTo(3L);
    }

    @Test
    @DisplayName("이미 등록된 동네와 같은 Zone ID로 변경하면 SAME_AS_CURRENT_ZONE 예외가 발생하고 등록 동네가 유지된다.")
    void changeZone_sameAsCurrentZone_throwsSameAsCurrentZone() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when & then
        assertThatThrownBy(() -> member.changeZone(10L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.SAME_AS_CURRENT_ZONE);
        assertThat(member.getZoneId()).isEqualTo(10L);
    }

    @Test
    @DisplayName("등록 동네가 있는 회원이 서울 비거주로 변경하면 zoneId가 null이 된다.")
    void clearZone_memberWithZone_setsZoneIdNull() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when
        member.clearZone();

        // then
        assertThat(member.getZoneId()).isNull();
    }

    @Test
    @DisplayName("이미 서울 비거주인 회원이 서울 비거주로 변경하면 ALREADY_NON_RESIDENT 예외가 발생한다.")
    void clearZone_nonSeoulResident_throwsAlreadyNonResident() {
        // given
        Member member = createPersistedMember(1L, null);

        // when & then
        assertThatThrownBy(member::clearZone)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.ALREADY_NON_RESIDENT);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 서울 비거주로 변경하면 INACTIVE_MEMBER 예외가 발생한다.")
    void clearZone_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(member::clearZone)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("현재 위치 Zone과 등록 동네가 일치하면 RESIDENT, 다르거나 비거주면 VISITOR로 판정한다.")
    void determineResidentType_returnsResidentOnlyWhenZonesMatch() {
        // given
        Member seoulMember = createPersistedMember(1L, 10L);
        Member nonSeoulMember = createPersistedMember(2L, null);

        // when & then
        assertThat(seoulMember.determineResidentType(10L)).isEqualTo(ResidentType.RESIDENT);
        assertThat(seoulMember.determineResidentType(20L)).isEqualTo(ResidentType.VISITOR);
        assertThat(seoulMember.determineResidentType(null)).isEqualTo(ResidentType.VISITOR);
        assertThat(nonSeoulMember.determineResidentType(10L)).isEqualTo(ResidentType.VISITOR);
    }

    @Test
    @DisplayName("회원 탈퇴 시 상태가 INACTIVE로 변경되고 이메일과 닉네임이 익명화된다.")
    void withdraw_activeMember_softDeletesAndAnonymizes() {
        // given
        Member member = createPersistedMember(42L, 10L);

        // when
        member.withdraw();

        // then
        assertThat(member.getStatus()).isEqualTo(MemberStatus.INACTIVE);
        assertThat(member.isInactive()).isTrue();
        assertThat(member.isActive()).isFalse();
        assertThat(member.getDeletedAt()).isNotNull();
        assertThat(member.getEmail()).isEqualTo("withdrawn_42");
        assertThat(member.getNickname()).isEqualTo("withdrawn_42");
        assertThat(member.getDisplayNickname()).isEqualTo("탈퇴한 회원");
    }

    @Test
    @DisplayName("식별자(memberId)가 없는 회원이 탈퇴를 시도하면 INVALID_MEMBER_INFO 예외가 발생한다.")
    void withdraw_withoutMemberId_throwsInvalidMemberInfo() {
        // given
        Member unsavedMember = Member.create("user@example.com", "미저장유저", "$2a$10$encoded", LocalDate.of(1998, 5, 10), Gender.MALE, 1L);

        // when & then
        assertThatThrownBy(unsavedMember::withdraw)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 닉네임을 변경하면 INACTIVE_MEMBER 예외가 발생한다.")
    void changeNickname_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(() -> member.changeNickname("다시변경"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 비밀번호를 변경하면 INACTIVE_MEMBER 예외가 발생한다.")
    void changePassword_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(() -> member.changePassword("$2a$10$another"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 프로필 이미지를 변경하면 INACTIVE_MEMBER 예외가 발생한다.")
    void changeProfileImage_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(() -> member.changeProfileImage("https://cdn.momentseoul.com/profiles/2.png"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 등록 동네를 변경하면 INACTIVE_MEMBER 예외가 발생한다.")
    void changeZone_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(() -> member.changeZone(3L))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("비활성(INACTIVE) 회원이 다시 탈퇴를 시도하면 INACTIVE_MEMBER 예외가 발생한다.")
    void withdraw_inactiveMember_throwsInactiveMember() {
        // given
        Member member = createInactiveMember(42L);

        // when & then
        assertThatThrownBy(member::withdraw)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("활성 회원의 표시용 프로필 이미지는 저장된 프로필 이미지 URL이다.")
    void getDisplayProfileImageUrl_activeMember_returnsStoredUrl() {
        // given
        Member member = createPersistedMember(1L, 10L);
        String uploadedUrl = "https://cdn.momentseoul.com/profiles/1.png";
        member.changeProfileImage(uploadedUrl);

        // when
        String displayUrl = member.getDisplayProfileImageUrl();

        // then
        assertThat(displayUrl).isEqualTo(uploadedUrl);
    }

    @Test
    @DisplayName("프로필 이미지를 바꾸지 않은 활성 회원의 표시용 프로필 이미지는 기본 이미지다.")
    void getDisplayProfileImageUrl_activeMemberWithDefaultImage_returnsDefaultImage() {
        // given
        Member member = createPersistedMember(1L, 10L);

        // when
        String displayUrl = member.getDisplayProfileImageUrl();

        // then
        assertThat(displayUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("탈퇴 회원은 저장된 프로필 이미지가 있어도 표시용 프로필 이미지로 기본 이미지를 반환한다.")
    void getDisplayProfileImageUrl_inactiveMember_returnsDefaultImage() {
        // given
        Member member = createPersistedMember(42L, 10L);
        member.changeProfileImage("https://cdn.momentseoul.com/profiles/42.png");
        member.withdraw();

        // when
        String displayUrl = member.getDisplayProfileImageUrl();

        // then
        assertThat(member.getProfileImageUrl()).isEqualTo("https://cdn.momentseoul.com/profiles/42.png");
        assertThat(displayUrl).isEqualTo("/images/default-profile.png");
    }

    private Member createPersistedMember(Long memberId, Long zoneId) {
        Member member = Member.create(
                "user" + memberId + "@example.com",
                "유저" + memberId,
                "$2a$10$encoded",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                zoneId
        );
        ReflectionTestUtils.setField(member, "memberId", memberId);
        return member;
    }

    private Member createInactiveMember(Long memberId) {
        Member member = createPersistedMember(memberId, 10L);
        member.withdraw();
        return member;
    }
}