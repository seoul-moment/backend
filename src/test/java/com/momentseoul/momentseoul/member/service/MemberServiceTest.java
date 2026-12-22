package com.momentseoul.momentseoul.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.config.StorageProperties;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.image.exception.ImageError;
import com.momentseoul.momentseoul.member.controller.dto.response.MemberProfileResponse;
import com.momentseoul.momentseoul.member.domain.Gender;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.resolver.CurrentLocation;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.sql.Date;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.security.crypto.password.PasswordEncoder;

@ServiceTest
@RequiredArgsConstructor
class MemberServiceTest {

    private static final double GANGNAM_LAT = 37.4981;
    private static final double GANGNAM_LNG = 127.0285;
    private static final double OUTSIDE_SEOUL_LAT = 35.1796;
    private static final double OUTSIDE_SEOUL_LNG = 129.0756;

    private final MemberService memberService;
    private final ZoneService zoneService;
    private final PasswordEncoder passwordEncoder;
    private final StorageProperties storageProperties;
    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("사용 중이지 않은 올바른 형식의 이메일은 isEmailAvailable이 true를 반환한다.")
    void isEmailAvailable_unusedValidEmail_returnsTrue() {
        // given
        String email = "newuser@example.com";

        // when
        boolean available = memberService.isEmailAvailable(email);

        // then
        assertThat(available).isTrue();
    }

    @Test
    @DisplayName("이미 사용 중인 이메일은 예외를 던지지 않고 isEmailAvailable이 false를 반환한다.")
    void isEmailAvailable_duplicateEmail_returnsFalse() {
        // given
        insertMember("duplicate@example.com", "기존유저");

        // when
        boolean available = memberService.isEmailAvailable("duplicate@example.com");

        // then
        assertThat(available).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"plainaddress", "user@", "@domain.com", "user@domain", "user @example.com"})
    @DisplayName("올바르지 않은 형식의 이메일로 중복 확인 시 INVALID_EMAIL 예외가 발생한다.")
    void isEmailAvailable_invalidEmailFormat_throwsInvalidEmail(String invalidEmail) {
        // given & when & then
        assertThatThrownBy(() -> memberService.isEmailAvailable(invalidEmail))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_EMAIL);
    }

    @Test
    @DisplayName("비로그인 상태에서 사용 중이지 않은 닉네임을 조회하면 isNicknameAvailable이 true를 반환한다.")
    void isNicknameAvailable_anonymousAndUnused_returnsTrue() {
        // given
        String nickname = "새닉네임";

        // when
        boolean available = memberService.isNicknameAvailable(nickname, null);

        // then
        assertThat(available).isTrue();
    }

    @Test
    @DisplayName("비로그인 상태에서 이미 사용 중인 닉네임을 조회하면 isNicknameAvailable이 false를 반환한다.")
    void isNicknameAvailable_anonymousAndDuplicate_returnsFalse() {
        // given
        insertMember("user@example.com", "모먼트서울");

        // when
        boolean available = memberService.isNicknameAvailable("모먼트서울", null);

        // then
        assertThat(available).isFalse();
    }

    @Test
    @DisplayName("로그인 상태에서 본인의 현재 닉네임을 조회하면 isNicknameAvailable이 true를 반환한다.")
    void isNicknameAvailable_loggedInAndOwnNickname_returnsTrue() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");

        // when
        boolean available = memberService.isNicknameAvailable("내닉네임", memberId);

        // then
        assertThat(available).isTrue();
    }

    @Test
    @DisplayName("로그인 상태에서 다른 회원이 사용 중인 닉네임을 조회하면 isNicknameAvailable이 false를 반환한다.")
    void isNicknameAvailable_loggedInAndOtherMemberNickname_returnsFalse() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");
        insertMember("other@example.com", "다른유저");

        // when
        boolean available = memberService.isNicknameAvailable("다른유저", memberId);

        // then
        assertThat(available).isFalse();
    }

    @Test
    @DisplayName("로그인 상태에서 아무도 사용하지 않는 닉네임을 조회하면 isNicknameAvailable이 true를 반환한다.")
    void isNicknameAvailable_loggedInAndUnusedNickname_returnsTrue() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");

        // when
        boolean available = memberService.isNicknameAvailable("새로운닉네임", memberId);

        // then
        assertThat(available).isTrue();
    }

    @ParameterizedTest
    @ValueSource(strings = {"가나", "열글자닉네임입니다요"})
    @DisplayName("닉네임 길이 경계값(2자, 10자)은 정상적으로 검증을 통과하고 사용 가능 여부를 반환한다.")
    void isNicknameAvailable_boundaryLengthNicknames_returnsTrue(String validNickname) {
        // given & when
        boolean available = memberService.isNicknameAvailable(validNickname, null);

        // then
        assertThat(available).isTrue();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"가", "열한글자닉네임입니다요", "공백 포함", " 앞공백", "뒤공백 ", "탭\t포함"})
    @DisplayName("닉네임이 2~10자 범위를 벗어나거나 공백을 포함하면 INVALID_NICKNAME 예외가 발생한다.")
    void isNicknameAvailable_invalidNicknameFormat_throwsInvalidNickname(String invalidNickname) {
        // given & when & then
        assertThatThrownBy(() -> memberService.isNicknameAvailable(invalidNickname, null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_NICKNAME);
    }

    @Test
    @DisplayName("현재 위치 Zone과 일치하는 등록 동네로 회원가입하면 비밀번호가 해싱되고 기본 프로필 이미지로 DB에 저장된다.")
    void signUp_withMatchingZone_savesMemberWithEncodedPasswordAndDefaultProfileImage() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long gangnamZoneId = gangnamLocation.zone().getZoneId();
        LocalDate birthDate = LocalDate.of(1998, 5, 10);

        // when
        Long memberId = memberService.signUp(
                "newuser@example.com",
                "모먼트서울",
                "password1234",
                birthDate,
                Gender.MALE,
                gangnamZoneId,
                gangnamLocation
        );

        // then
        assertThat(memberId).isNotNull();
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                """
                SELECT email, nickname, password, profile_image_url, birth_date, gender, zone_id, status
                FROM member
                WHERE member_id = ?
                """,
                memberId
        );
        assertThat(saved.get("email")).isEqualTo("newuser@example.com");
        assertThat(saved.get("nickname")).isEqualTo("모먼트서울");
        String encodedPassword = (String) saved.get("password");
        assertThat(encodedPassword).isNotEqualTo("password1234");
        assertThat(passwordEncoder.matches("password1234", encodedPassword)).isTrue();
        assertThat(saved.get("profile_image_url")).isEqualTo("/images/default-profile.png");
        assertThat(((Date) saved.get("birth_date")).toLocalDate()).isEqualTo(birthDate);
        assertThat(saved.get("gender")).isEqualTo("MALE");
        assertThat(saved.get("zone_id")).isEqualTo(gangnamZoneId);
        assertThat(saved.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("서울 비거주(zoneId가 null)로 위치 좌표 없이 회원가입하면 zone_id가 NULL로 DB에 저장된다.")
    void signUp_nonSeoulResidentWithoutCoordinates_savesMemberWithNullZoneId() {
        // given
        LocalDate birthDate = LocalDate.of(2000, 1, 1);

        // when
        Long memberId = memberService.signUp(
                "visitor@example.com",
                "서울방문객",
                "password1234",
                birthDate,
                Gender.FEMALE,
                null,
                CurrentLocation.empty()
        );

        // then
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT email, nickname, zone_id, status FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(saved.get("email")).isEqualTo("visitor@example.com");
        assertThat(saved.get("nickname")).isEqualTo("서울방문객");
        assertThat(saved.get("zone_id")).isNull();
        assertThat(saved.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("서울 내부 좌표여도 서울 비거주(zoneId가 null)를 선택하면 zone_id가 NULL로 저장된다.")
    void signUp_nonSeoulResidentWithSeoulCoordinates_savesNullZoneId() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();

        // when
        Long memberId = memberService.signUp(
                "visitor2@example.com",
                "방문객유저",
                "password1234",
                LocalDate.of(1995, 3, 15),
                Gender.MALE,
                null,
                gangnamLocation
        );

        // then
        Long savedZoneId = jdbcTemplate.queryForObject(
                "SELECT zone_id FROM member WHERE member_id = ?",
                Long.class,
                memberId
        );
        assertThat(savedZoneId).isNull();
    }

    @Test
    @DisplayName("탈퇴하여 이메일과 닉네임이 익명화된 회원의 이전 정보로는 재가입할 수 있다.")
    void signUp_withdrawnMemberOriginalEmailAndNickname_succeeds() {
        // given
        Long withdrawnId = insertMember("rejoin@example.com", "재가입유저");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + withdrawnId, "withdrawn_" + withdrawnId, withdrawnId
        );

        // when
        Long newMemberId = memberService.signUp(
                "rejoin@example.com",
                "재가입유저",
                "password1234",
                LocalDate.of(1999, 8, 20),
                Gender.FEMALE,
                null,
                CurrentLocation.empty()
        );

        // then
        assertThat(newMemberId).isNotEqualTo(withdrawnId);
        String savedEmail = jdbcTemplate.queryForObject(
                "SELECT email FROM member WHERE member_id = ?",
                String.class,
                newMemberId
        );
        assertThat(savedEmail).isEqualTo("rejoin@example.com");
    }

    @Test
    @DisplayName("올바르지 않은 이메일로 회원가입하면 INVALID_EMAIL 예외가 발생한다.")
    void signUp_invalidEmail_throwsInvalidEmail() {
        // given & when & then
        assertThatThrownBy(() -> memberService.signUp(
                "invalid-email", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_EMAIL);
    }

    @Test
    @DisplayName("규칙에 맞지 않는 닉네임으로 회원가입하면 INVALID_NICKNAME 예외가 발생한다.")
    void signUp_invalidNickname_throwsInvalidNickname() {
        // given & when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "공백 닉네임", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_NICKNAME);
    }

    @Test
    @DisplayName("비밀번호가 8자 미만이면 회원가입 시 INVALID_PASSWORD 예외가 발생한다.")
    void signUp_shortPassword_throwsInvalidPassword() {
        // given & when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "1234567", LocalDate.of(1998, 5, 10), Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);
    }

    @Test
    @DisplayName("생년월일이 null이면 회원가입 시 INVALID_MEMBER_INFO 예외가 발생한다.")
    void signUp_nullBirthDate_throwsInvalidMemberInfo() {
        // given & when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "password1234", null, Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("성별이 null이면 회원가입 시 INVALID_MEMBER_INFO 예외가 발생한다.")
    void signUp_nullGender_throwsInvalidMemberInfo() {
        // given & when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), null, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("이미 사용 중인 이메일로 회원가입하면 DUPLICATE_EMAIL 예외가 발생한다.")
    void signUp_duplicateEmail_throwsDuplicateEmail() {
        // given
        insertMember("taken@example.com", "기존유저");

        // when & then
        assertThatThrownBy(() -> memberService.signUp(
                "taken@example.com", "새유저", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.DUPLICATE_EMAIL);
    }

    @Test
    @DisplayName("이미 사용 중인 닉네임으로 회원가입하면 DUPLICATE_NICKNAME 예외가 발생한다.")
    void signUp_duplicateNickname_throwsDuplicateNickname() {
        // given
        insertMember("existing@example.com", "중복닉네임");

        // when & then
        assertThatThrownBy(() -> memberService.signUp(
                "new@example.com", "중복닉네임", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE, null, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.DUPLICATE_NICKNAME);
    }

    @Test
    @DisplayName("등록 동네를 선택했지만 위치 좌표가 누락되면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void signUp_withZoneIdAndMissingCoordinates_throwsMissingLocationHeader() {
        // given
        Long gangnamZoneId = insertGangnamZone();

        // when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE,
                gangnamZoneId, CurrentLocation.empty()
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("등록 동네를 선택했지만 현재 좌표가 서울 서비스 지역 밖이면 OUT_OF_SERVICE_AREA 예외가 발생한다.")
    void signUp_withZoneIdAndOutOfServiceArea_throwsOutOfServiceArea() {
        // given
        Long gangnamZoneId = insertGangnamZone();
        CurrentLocation outsideSeoul = new CurrentLocation(OUTSIDE_SEOUL_LAT, OUTSIDE_SEOUL_LNG, null);

        // when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE,
                gangnamZoneId, outsideSeoul
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.OUT_OF_SERVICE_AREA);
    }

    @Test
    @DisplayName("선택한 등록 동네가 현재 좌표로 판정된 Zone과 다르면 INVALID_MEMBER_INFO 예외가 발생한다.")
    void signUp_withZoneIdMismatchCurrentZone_throwsInvalidMemberInfo() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long mapoZoneId = insertMapoZone();

        // when & then
        assertThatThrownBy(() -> memberService.signUp(
                "user@example.com", "모먼트서울", "password1234", LocalDate.of(1998, 5, 10), Gender.MALE,
                mapoZoneId, gangnamLocation
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_MEMBER_INFO);
    }

    @Test
    @DisplayName("등록 동네가 있는 활성 회원의 정보를 조회하면 기본 정보와 등록 동네를 반환한다.")
    void getProfile_memberWithZone_returnsProfileWithZone() {
        // given
        Long gangnamZoneId = insertGangnamZone();
        Long memberId = insertMember(
                "resident@example.com",
                "강남주민",
                "https://cdn.momentseoul.site/profiles/resident.png",
                LocalDate.of(1996, 3, 15),
                Gender.FEMALE,
                gangnamZoneId,
                "ACTIVE"
        );

        // when
        MemberProfileResponse profile = memberService.getProfile(memberId);

        // then
        assertThat(profile.memberId()).isEqualTo(memberId);
        assertThat(profile.email()).isEqualTo("resident@example.com");
        assertThat(profile.nickname()).isEqualTo("강남주민");
        assertThat(profile.profileImageUrl()).isEqualTo("https://cdn.momentseoul.site/profiles/resident.png");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(1996, 3, 15));
        assertThat(profile.gender()).isEqualTo(Gender.FEMALE);
        assertThat(profile.zone()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("서울 비거주(zoneId가 null) 활성 회원의 정보를 조회하면 zone이 null로 반환된다.")
    void getProfile_memberWithoutZone_returnsProfileWithNullZone() {
        // given
        Long memberId = insertMember(
                "visitor@example.com",
                "서울방문객",
                "/images/default-profile.png",
                LocalDate.of(2000, 1, 1),
                Gender.MALE,
                null,
                "ACTIVE"
        );

        // when
        MemberProfileResponse profile = memberService.getProfile(memberId);

        // then
        assertThat(profile.memberId()).isEqualTo(memberId);
        assertThat(profile.email()).isEqualTo("visitor@example.com");
        assertThat(profile.nickname()).isEqualTo("서울방문객");
        assertThat(profile.profileImageUrl()).isEqualTo("/images/default-profile.png");
        assertThat(profile.birthDate()).isEqualTo(LocalDate.of(2000, 1, 1));
        assertThat(profile.gender()).isEqualTo(Gender.MALE);
        assertThat(profile.zone()).isNull();
    }

    @Test
    @DisplayName("존재하지 않는 회원 ID로 내 정보를 조회하면 NOT_FOUND 예외가 발생한다.")
    void getProfile_nonExistingMember_throwsNotFound() {
        // given
        Long nonExistingMemberId = 999L;

        // when & then
        assertThatThrownBy(() -> memberService.getProfile(nonExistingMemberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원의 정보를 조회하면 INACTIVE_MEMBER 예외가 발생한다.")
    void getProfile_inactiveMember_throwsInactiveMember() {
        // given
        Long memberId = insertMember(
                "withdrawn@example.com",
                "탈퇴유저",
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "INACTIVE"
        );

        // when & then
        assertThatThrownBy(() -> memberService.getProfile(memberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("유효한 새 닉네임으로 변경하면 DB의 닉네임과 수정 일시가 갱신된다.")
    void changeNickname_validNewNickname_updatesNicknameInDb() {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");
        LocalDateTime pastTime = LocalDateTime.of(2025, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", pastTime, memberId);

        // when
        memberService.changeNickname(memberId, "새로운닉네임");

        // then
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT nickname, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(saved.get("nickname")).isEqualTo("새로운닉네임");
        assertThat((LocalDateTime) saved.get("updated_at")).isAfter(pastTime);
    }

    @ParameterizedTest
    @ValueSource(strings = {"가나", "열글자닉네임입니다요"})
    @DisplayName("닉네임 길이 경계값(2자, 10자)으로 변경하면 DB에 정상 반영된다.")
    void changeNickname_boundaryLengthNicknames_updatesNicknameInDb(String boundaryNickname) {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");

        // when
        memberService.changeNickname(memberId, boundaryNickname);

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo(boundaryNickname);
    }

    @Test
    @DisplayName("본인의 현재 닉네임과 동일한 닉네임으로 변경 요청해도 중복 예외 없이 성공한다.")
    void changeNickname_sameAsCurrentNickname_succeedsAndKeepsNickname() {
        // given
        Long memberId = insertMember("user@example.com", "내닉네임");

        // when
        memberService.changeNickname(memberId, "내닉네임");

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("내닉네임");
    }

    @Test
    @DisplayName("탈퇴하여 익명화된 회원의 이전 닉네임으로는 정상 변경할 수 있다.")
    void changeNickname_withdrawnMemberOriginalNickname_succeeds() {
        // given
        Long withdrawnId = insertMember("withdrawn@example.com", "예전닉네임");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + withdrawnId, "withdrawn_" + withdrawnId, withdrawnId
        );
        Long activeMemberId = insertMember("active@example.com", "현재닉네임");

        // when
        memberService.changeNickname(activeMemberId, "예전닉네임");

        // then
        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                activeMemberId
        );
        assertThat(savedNickname).isEqualTo("예전닉네임");
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"가", "열한글자닉네임입니다요", "공백 포함", " 앞공백", "뒤공백 ", "탭\t포함"})
    @DisplayName("닉네임이 2~10자 범위를 벗어나거나 공백을 포함하면 변경 시 INVALID_NICKNAME 예외가 발생하고 기존 닉네임이 유지된다.")
    void changeNickname_invalidNicknameFormat_throwsInvalidNickname(String invalidNickname) {
        // given
        Long memberId = insertMember("user@example.com", "기존닉네임");

        // when & then
        assertThatThrownBy(() -> memberService.changeNickname(memberId, invalidNickname))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_NICKNAME);

        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("기존닉네임");
    }

    @Test
    @DisplayName("다른 회원이 이미 사용 중인 닉네임으로 변경하면 DUPLICATE_NICKNAME 예외가 발생하고 기존 닉네임이 유지된다.")
    void changeNickname_duplicateWithOtherMember_throwsDuplicateNickname() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임");
        insertMember("other@example.com", "다른유저");

        // when & then
        assertThatThrownBy(() -> memberService.changeNickname(memberId, "다른유저"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.DUPLICATE_NICKNAME);

        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("내닉네임");
    }

    @Test
    @DisplayName("존재하지 않는 회원의 닉네임을 변경하면 NOT_FOUND 예외가 발생한다.")
    void changeNickname_nonExistingMember_throwsNotFound() {
        // given
        Long nonExistingMemberId = 999L;

        // when & then
        assertThatThrownBy(() -> memberService.changeNickname(nonExistingMemberId, "새닉네임"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한(INACTIVE) 회원이 닉네임을 변경하면 INACTIVE_MEMBER 예외가 발생하고 기존 닉네임이 유지된다.")
    void changeNickname_inactiveMember_throwsInactiveMember() {
        // given
        Long memberId = insertMember("inactive@example.com", "탈퇴유저");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + memberId, "withdrawn_" + memberId, memberId
        );

        // when & then
        assertThatThrownBy(() -> memberService.changeNickname(memberId, "새닉네임"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);

        String savedNickname = jdbcTemplate.queryForObject(
                "SELECT nickname FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedNickname).isEqualTo("withdrawn_" + memberId);
    }

    @Test
    @DisplayName("올바른 현재 비밀번호와 새 비밀번호로 변경하면 DB에 해싱된 새 비밀번호가 저장된다.")
    void changePassword_validRequest_updatesEncodedPasswordInDb() {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String jti = UUID.randomUUID().toString();

        // when
        memberService.changePassword(memberId, "currentPass123", "newPassword123", jti, Duration.ofMinutes(10));

        // then
        String savedPassword = jdbcTemplate.queryForObject(
                "SELECT password FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedPassword).isNotEqualTo("newPassword123");
        assertThat(passwordEncoder.matches("newPassword123", savedPassword)).isTrue();
        assertThat(passwordEncoder.matches("currentPass123", savedPassword)).isFalse();
    }

    @Test
    @DisplayName("비밀번호 변경에 성공하면 Redis의 Refresh Token을 삭제하고 Access Token을 남은 만료 시간만큼 블랙리스트에 등록한다.")
    void changePassword_validRequest_deletesRefreshTokenAndBlacklistsAccessToken() {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String refreshKey = "refresh-token:" + memberId;
        redisTemplate.opsForValue().set(refreshKey, "stored-refresh-token", Duration.ofDays(14));
        String jti = UUID.randomUUID().toString();

        // when
        memberService.changePassword(memberId, "currentPass123", "newPassword123", jti, Duration.ofMinutes(15));

        // then
        assertThat(redisTemplate.hasKey(refreshKey)).isFalse();
        String blacklistKey = "access-token:blacklist:" + jti;
        assertThat(redisTemplate.hasKey(blacklistKey)).isTrue();
        Long ttl = redisTemplate.getExpire(blacklistKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(900L);
    }

    @Test
    @DisplayName("현재 비밀번호가 일치하지 않으면 PASSWORD_MISMATCH 예외가 발생하고 비밀번호와 토큰이 유지된다.")
    void changePassword_wrongCurrentPassword_throwsPasswordMismatch() {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String refreshKey = "refresh-token:" + memberId;
        redisTemplate.opsForValue().set(refreshKey, "stored-refresh-token", Duration.ofDays(14));
        String jti = UUID.randomUUID().toString();

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                memberId, "wrongPassword", "newPassword123", jti, Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.PASSWORD_MISMATCH);

        String savedPassword = jdbcTemplate.queryForObject(
                "SELECT password FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(passwordEncoder.matches("currentPass123", savedPassword)).isTrue();
        assertThat(redisTemplate.opsForValue().get(refreshKey)).isEqualTo("stored-refresh-token");
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @DisplayName("현재 비밀번호가 null이거나 비어 있으면 PASSWORD_MISMATCH 예외가 발생한다.")
    void changePassword_nullOrEmptyCurrentPassword_throwsPasswordMismatch(String currentPassword) {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                memberId, currentPassword, "newPassword123", UUID.randomUUID().toString(), Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.PASSWORD_MISMATCH);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"1234567"})
    @DisplayName("새 비밀번호가 null이거나 8자 미만이면 INVALID_PASSWORD 예외가 발생하고 비밀번호와 토큰이 유지된다.")
    void changePassword_invalidNewPassword_throwsInvalidPassword(String newPassword) {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String refreshKey = "refresh-token:" + memberId;
        redisTemplate.opsForValue().set(refreshKey, "stored-refresh-token", Duration.ofDays(14));
        String jti = UUID.randomUUID().toString();

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                memberId, "currentPass123", newPassword, jti, Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_PASSWORD);

        String savedPassword = jdbcTemplate.queryForObject(
                "SELECT password FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(passwordEncoder.matches("currentPass123", savedPassword)).isTrue();
        assertThat(redisTemplate.opsForValue().get(refreshKey)).isEqualTo("stored-refresh-token");
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @Test
    @DisplayName("새 비밀번호가 현재 비밀번호와 같으면 SAME_AS_CURRENT_PASSWORD 예외가 발생하고 비밀번호와 토큰이 유지된다.")
    void changePassword_sameAsCurrentPassword_throwsSameAsCurrentPassword() {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        String refreshKey = "refresh-token:" + memberId;
        redisTemplate.opsForValue().set(refreshKey, "stored-refresh-token", Duration.ofDays(14));
        String jti = UUID.randomUUID().toString();

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                memberId, "currentPass123", "currentPass123", jti, Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.SAME_AS_CURRENT_PASSWORD);

        assertThat(redisTemplate.opsForValue().get(refreshKey)).isEqualTo("stored-refresh-token");
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @Test
    @DisplayName("탈퇴한 회원이 비밀번호를 변경하려 하면 INACTIVE_MEMBER 예외가 발생한다.")
    void changePassword_inactiveMember_throwsInactiveMember() {
        // given
        Long memberId = insertMemberWithRawPassword("user@example.com", "모먼트서울", "currentPass123");
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                memberId, "currentPass123", "newPassword123", UUID.randomUUID().toString(), Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("존재하지 않는 회원의 비밀번호를 변경하려 하면 NOT_FOUND 예외가 발생한다.")
    void changePassword_nonExistingMember_throwsNotFound() {
        // given
        Long nonExistingMemberId = 999L;

        // when & then
        assertThatThrownBy(() -> memberService.changePassword(
                nonExistingMemberId, "currentPass123", "newPassword123", UUID.randomUUID().toString(), Duration.ofMinutes(10)
        ))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("서비스 이미지 저장소 URL로 프로필 이미지를 변경하면 DB가 갱신되고 변경된 URL을 반환한다.")
    void changeProfileImage_validStorageUrl_updatesDbAndReturnsUrl() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", initialUpdatedAt, memberId);
        String newImageUrl = validImageUrl("jpg");

        // when
        String updatedUrl = memberService.changeProfileImage(memberId, newImageUrl);

        // then
        assertThat(updatedUrl).isEqualTo(newImageUrl);
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT profile_image_url, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(saved.get("profile_image_url")).isEqualTo(newImageUrl);
        assertThat((LocalDateTime) saved.get("updated_at")).isAfter(initialUpdatedAt);
    }

    @Test
    @DisplayName("프로필 이미지 변경 시 null을 전달하면 기본 프로필 이미지로 DB가 복귀된다.")
    void changeProfileImage_nullUrl_resetsToDefaultImageInDb() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String existingUrl = validImageUrl("png");
        jdbcTemplate.update("UPDATE member SET profile_image_url = ? WHERE member_id = ?", existingUrl, memberId);

        // when
        String updatedUrl = memberService.changeProfileImage(memberId, null);

        // then
        assertThat(updatedUrl).isEqualTo("/images/default-profile.png");
        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("외부 도메인의 이미지 URL로 프로필 이미지를 변경하면 INVALID_IMAGE_URL 예외가 발생하고 DB는 변경되지 않는다.")
    void changeProfileImage_externalUrl_throwsInvalidImageUrlWithoutUpdatingDb() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String externalUrl = "https://evil.example.com/" + storageProperties.bucket() + "/" + UUID.randomUUID() + ".jpg";

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, externalUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @ParameterizedTest
    @ValueSource(strings = {"", "   "})
    @DisplayName("빈 문자열이나 공백 URL로 프로필 이미지를 변경하면 INVALID_IMAGE_URL 예외가 발생하고 DB는 변경되지 않는다.")
    void changeProfileImage_blankUrl_throwsInvalidImageUrlWithoutUpdatingDb(String blankUrl) {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String existingUrl = validImageUrl("webp");
        jdbcTemplate.update("UPDATE member SET profile_image_url = ? WHERE member_id = ?", existingUrl, memberId);

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, blankUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo(existingUrl);
    }

    @Test
    @DisplayName("버킷이 다른 저장소 URL로 프로필 이미지를 변경하면 INVALID_IMAGE_URL 예외가 발생한다.")
    void changeProfileImage_differentBucketUrl_throwsInvalidImageUrl() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String wrongBucketUrl = storageProperties.publicUrl() + "/other-bucket/" + UUID.randomUUID() + ".jpg";

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, wrongBucketUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("허용되지 않은 확장자의 저장소 URL로 프로필 이미지를 변경하면 INVALID_IMAGE_URL 예외가 발생한다.")
    void changeProfileImage_disallowedExtensionUrl_throwsInvalidImageUrl() {
        // given
        Long memberId = insertMember("profile@example.com", "프로필유저");
        String gifUrl = validImageUrl("gif");

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, gifUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ImageError.INVALID_IMAGE_URL);
    }

    @Test
    @DisplayName("존재하지 않는 회원이 프로필 이미지를 변경하면 NOT_FOUND 예외가 발생한다.")
    void changeProfileImage_nonExistingMember_throwsNotFound() {
        // given
        String newImageUrl = validImageUrl("jpg");

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(999L, newImageUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 프로필 이미지를 변경하면 INACTIVE_MEMBER 예외가 발생하고 DB는 변경되지 않는다.")
    void changeProfileImage_inactiveMemberWithValidUrl_throwsInactiveMemberWithoutUpdatingDb() {
        // given
        Long memberId = insertMember("withdrawn@example.com", "탈퇴유저");
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );
        String newImageUrl = validImageUrl("jpg");

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, newImageUrl))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo("/images/default-profile.png");
    }

    @Test
    @DisplayName("탈퇴한 회원이 프로필 이미지를 null로 초기화하려 하면 INACTIVE_MEMBER 예외가 발생하고 DB는 변경되지 않는다.")
    void changeProfileImage_inactiveMemberWithNull_throwsInactiveMemberWithoutUpdatingDb() {
        // given
        Long memberId = insertMember("withdrawn@example.com", "탈퇴유저");
        String existingUrl = validImageUrl("png");
        jdbcTemplate.update(
                "UPDATE member SET profile_image_url = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                existingUrl, memberId
        );

        // when & then
        assertThatThrownBy(() -> memberService.changeProfileImage(memberId, null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);

        String savedUrl = jdbcTemplate.queryForObject(
                "SELECT profile_image_url FROM member WHERE member_id = ?",
                String.class,
                memberId
        );
        assertThat(savedUrl).isEqualTo(existingUrl);
    }

    @Test
    @DisplayName("올바른 비밀번호로 회원 탈퇴하면 회원이 익명화·비활성화되고 본인 좋아요 삭제와 토큰 무효화가 반영된다.")
    void withdraw_validPassword_softDeletesMemberDeletesLikesAndInvalidatesTokens() {
        // given
        Long zoneId = insertGangnamZone();
        Long memberId = insertMemberWithRawPassword("withdraw@example.com", "탈퇴예정", "password1234");
        Long otherMemberId = insertMemberWithRawPassword("other@example.com", "다른유저", "password1234");
        Long ownPostId = insertPost(memberId, zoneId);
        Long otherPostId = insertPost(otherMemberId, zoneId);
        insertPostLike(ownPostId, memberId);
        insertPostLike(otherPostId, memberId);
        insertPostLike(ownPostId, otherMemberId);

        String jti = "withdraw-access-jti";
        redisTemplate.opsForValue().set("refresh-token:" + memberId, "stored-refresh-token", Duration.ofDays(14));

        // when
        memberService.withdraw(memberId, "password1234", jti, Duration.ofMinutes(20));

        // then
        Map<String, Object> memberRow = jdbcTemplate.queryForMap(
                "SELECT email, nickname, status, deleted_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(memberRow.get("email")).isEqualTo("withdrawn_" + memberId);
        assertThat(memberRow.get("nickname")).isEqualTo("withdrawn_" + memberId);
        assertThat(memberRow.get("status")).isEqualTo("INACTIVE");
        assertThat(memberRow.get("deleted_at")).isNotNull();

        Long memberLikeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, memberId
        );
        Long otherMemberLikeCount = jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, otherMemberId
        );
        String ownPostStatus = jdbcTemplate.queryForObject(
                "SELECT status FROM post WHERE post_id = ?", String.class, ownPostId
        );
        assertThat(memberLikeCount).isZero();
        assertThat(otherMemberLikeCount).isEqualTo(1L);
        assertThat(ownPostStatus).isEqualTo("ACTIVE");

        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isTrue();
    }

    @Test
    @DisplayName("비밀번호가 일치하지 않으면 PASSWORD_MISMATCH 예외가 발생하고 회원 상태·좋아요·토큰이 유지된다.")
    void withdraw_wrongPassword_throwsPasswordMismatchAndPreservesState() {
        // given
        Long zoneId = insertGangnamZone();
        Long memberId = insertMemberWithRawPassword("keep@example.com", "유지유저", "password1234");
        Long postId = insertPost(memberId, zoneId);
        insertPostLike(postId, memberId);
        String jti = "keep-access-jti";
        redisTemplate.opsForValue().set("refresh-token:" + memberId, "stored-refresh-token", Duration.ofDays(14));

        // when & then
        assertThatThrownBy(() -> memberService.withdraw(memberId, "wrongPassword", jti, Duration.ofMinutes(20)))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.PASSWORD_MISMATCH);

        Map<String, Object> memberRow = jdbcTemplate.queryForMap(
                "SELECT email, nickname, status, deleted_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(memberRow.get("email")).isEqualTo("keep@example.com");
        assertThat(memberRow.get("nickname")).isEqualTo("유지유저");
        assertThat(memberRow.get("status")).isEqualTo("ACTIVE");
        assertThat(memberRow.get("deleted_at")).isNull();
        assertThat(jdbcTemplate.queryForObject(
                "SELECT COUNT(*) FROM post_like WHERE member_id = ?", Long.class, memberId
        )).isEqualTo(1L);
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId)).isEqualTo("stored-refresh-token");
        assertThat(redisTemplate.hasKey("access-token:blacklist:" + jti)).isFalse();
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {"   "})
    @DisplayName("탈퇴 요청 비밀번호가 null이거나 공백이면 PASSWORD_MISMATCH 예외가 발생한다.")
    void withdraw_nullOrBlankPassword_throwsPasswordMismatch(String blankPassword) {
        // given
        Long memberId = insertMemberWithRawPassword("blank@example.com", "공백비번", "password1234");

        // when & then
        assertThatThrownBy(() -> memberService.withdraw(memberId, blankPassword, "jti-blank", Duration.ofMinutes(10)))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.PASSWORD_MISMATCH);
    }

    @Test
    @DisplayName("존재하지 않는 회원이 탈퇴를 시도하면 NOT_FOUND 예외가 발생한다.")
    void withdraw_nonExistingMember_throwsNotFound() {
        // given & when & then
        assertThatThrownBy(() -> memberService.withdraw(999999L, "password1234", "jti-missing", Duration.ofMinutes(10)))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("이미 탈퇴한 회원이 다시 탈퇴를 시도하면 INACTIVE_MEMBER 예외가 발생한다.")
    void withdraw_alreadyInactiveMember_throwsInactiveMember() {
        // given
        Long memberId = insertMemberWithRawPassword("inactive@example.com", "이미탈퇴", "password1234");
        memberService.withdraw(memberId, "password1234", "jti-first", Duration.ofMinutes(10));

        // when & then
        assertThatThrownBy(() -> memberService.withdraw(memberId, "password1234", "jti-second", Duration.ofMinutes(10)))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    @Test
    @DisplayName("회원 탈퇴 후 동일한 이메일과 닉네임으로 다시 회원가입할 수 있다.")
    void withdraw_thenSignUpWithOriginalEmailAndNickname_succeeds() {
        // given
        Long withdrawnMemberId = insertMemberWithRawPassword("rejoin@example.com", "재가입유저", "password1234");
        memberService.withdraw(withdrawnMemberId, "password1234", "jti-rejoin", Duration.ofMinutes(10));

        // when
        Long newMemberId = memberService.signUp(
                "rejoin@example.com",
                "재가입유저",
                "newPassword1234",
                LocalDate.of(1999, 8, 20),
                Gender.FEMALE,
                null,
                CurrentLocation.empty()
        );

        // then
        assertThat(newMemberId).isNotEqualTo(withdrawnMemberId);
        Map<String, Object> newMemberRow = jdbcTemplate.queryForMap(
                "SELECT email, nickname, status FROM member WHERE member_id = ?",
                newMemberId
        );
        assertThat(newMemberRow.get("email")).isEqualTo("rejoin@example.com");
        assertThat(newMemberRow.get("nickname")).isEqualTo("재가입유저");
        assertThat(newMemberRow.get("status")).isEqualTo("ACTIVE");
    }

    @Test
    @DisplayName("다른 동네가 등록된 회원이 현재 위치 Zone으로 등록 동네를 변경하면 DB의 zone_id와 수정 일시가 갱신된다.")
    void changeZone_differentRegisteredZone_updatesZoneIdInDb() {
        // given
        Long mapoZoneId = insertMapoZone();
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long memberId = insertMember(
                "resident@example.com", "마포주민", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, mapoZoneId, "ACTIVE"
        );
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", initialUpdatedAt, memberId);

        // when
        memberService.changeZone(memberId, gangnamLocation.zone());

        // then
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT zone_id, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(((Number) saved.get("zone_id")).longValue()).isEqualTo(gangnamLocation.zone().getZoneId());
        assertThat((LocalDateTime) saved.get("updated_at")).isAfter(initialUpdatedAt);
    }

    @Test
    @DisplayName("서울 비거주(zoneId가 null) 회원이 현재 위치 Zone으로 등록 동네를 변경하면 DB에 zone_id가 저장된다.")
    void changeZone_nonSeoulResident_savesZoneIdInDb() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long memberId = insertMember("visitor@example.com", "서울방문객");

        // when
        memberService.changeZone(memberId, gangnamLocation.zone());

        // then
        Long savedZoneId = jdbcTemplate.queryForObject(
                "SELECT zone_id FROM member WHERE member_id = ?",
                Long.class,
                memberId
        );
        assertThat(savedZoneId).isEqualTo(gangnamLocation.zone().getZoneId());
    }

    @Test
    @DisplayName("이미 등록된 동네와 같은 Zone으로 변경하면 SAME_AS_CURRENT_ZONE 예외가 발생하고 DB의 수정 일시가 유지된다.")
    void changeZone_sameAsRegisteredZone_throwsSameAsCurrentZoneWithoutUpdatingDb() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long gangnamZoneId = gangnamLocation.zone().getZoneId();
        Long memberId = insertMember(
                "resident@example.com", "강남주민", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId, "ACTIVE"
        );
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", initialUpdatedAt, memberId);

        // when & then
        assertThatThrownBy(() -> memberService.changeZone(memberId, gangnamLocation.zone()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.SAME_AS_CURRENT_ZONE);
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT zone_id, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(((Number) saved.get("zone_id")).longValue()).isEqualTo(gangnamZoneId);
        assertThat((LocalDateTime) saved.get("updated_at")).isEqualTo(initialUpdatedAt);
    }

    @Test
    @DisplayName("존재하지 않는 회원 ID로 등록 동네를 변경하면 NOT_FOUND 예외가 발생한다.")
    void changeZone_nonExistingMember_throwsNotFound() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long nonExistingMemberId = 999L;

        // when & then
        assertThatThrownBy(() -> memberService.changeZone(nonExistingMemberId, gangnamLocation.zone()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 등록 동네를 변경하면 INACTIVE_MEMBER 예외가 발생하고 DB의 zone_id가 유지된다.")
    void changeZone_inactiveMember_throwsInactiveMemberWithoutUpdatingDb() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long memberId = insertMember(
                "withdrawn@example.com", "탈퇴유저", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, null, "INACTIVE"
        );

        // when & then
        assertThatThrownBy(() -> memberService.changeZone(memberId, gangnamLocation.zone()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
        Long savedZoneId = jdbcTemplate.queryForObject(
                "SELECT zone_id FROM member WHERE member_id = ?",
                Long.class,
                memberId
        );
        assertThat(savedZoneId).isNull();
    }

    @Test
    @DisplayName("등록 동네를 변경하면 Redis에 30일 뒤 변경 가능 일시가 30일 TTL로 저장된다.")
    void changeZone_success_savesCooldownInRedis() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long memberId = insertMember("visitor@example.com", "서울방문객");

        // when
        memberService.changeZone(memberId, gangnamLocation.zone());

        // then
        String redisKey = "member:zone-change-cooldown:" + memberId;
        String savedAvailableAt = redisTemplate.opsForValue().get(redisKey);
        assertThat(OffsetDateTime.parse(savedAvailableAt)).isEqualTo(fixedNow().plusDays(30));
        Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(Duration.ofDays(30).toSeconds());
    }

    @Test
    @DisplayName("등록 동네 변경 후 30일 이내에 다시 변경하면 ZONE_CHANGE_COOLDOWN 예외와 변경 가능 일시가 반환되고 DB는 변경되지 않는다.")
    void changeZone_withinCooldown_throwsZoneChangeCooldownWithoutUpdatingDb() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long mapoZoneId = insertMapoZone();
        Long memberId = insertMember(
                "resident@example.com", "마포주민", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, mapoZoneId, "ACTIVE"
        );
        memberService.clearZone(memberId);

        // when & then
        assertThatThrownBy(() -> memberService.changeZone(memberId, gangnamLocation.zone()))
                .isInstanceOf(CoreException.class)
                .satisfies(e -> {
                    CoreException exception = (CoreException) e;
                    assertThat(exception.getErrorCode()).isEqualTo(MemberError.ZONE_CHANGE_COOLDOWN);
                    assertThat(exception.getData()).isEqualTo(Map.of("availableAt", fixedNow().plusDays(30)));
                });
        assertThat(findMemberZoneId(memberId)).isNull();
    }

    @Test
    @DisplayName("등록 동네가 있는 회원이 서울 비거주로 변경하면 DB의 zone_id가 NULL로 갱신되고 변경 제한이 기록된다.")
    void clearZone_memberWithZone_setsZoneIdNullAndSavesCooldown() {
        // given
        Long gangnamZoneId = insertGangnamZone();
        Long memberId = insertMember(
                "resident@example.com", "강남주민", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId, "ACTIVE"
        );
        LocalDateTime initialUpdatedAt = LocalDateTime.of(2026, 1, 1, 0, 0);
        jdbcTemplate.update("UPDATE member SET updated_at = ? WHERE member_id = ?", initialUpdatedAt, memberId);

        // when
        memberService.clearZone(memberId);

        // then
        Map<String, Object> saved = jdbcTemplate.queryForMap(
                "SELECT zone_id, updated_at FROM member WHERE member_id = ?",
                memberId
        );
        assertThat(saved.get("zone_id")).isNull();
        assertThat((LocalDateTime) saved.get("updated_at")).isAfter(initialUpdatedAt);
        assertThat(redisTemplate.hasKey("member:zone-change-cooldown:" + memberId)).isTrue();
    }

    @Test
    @DisplayName("이미 서울 비거주인 회원이 서울 비거주로 변경하면 ALREADY_NON_RESIDENT 예외가 발생하고 변경 제한이 기록되지 않는다.")
    void clearZone_nonSeoulResident_throwsAlreadyNonResidentWithoutCooldown() {
        // given
        Long memberId = insertMember("visitor@example.com", "서울방문객");

        // when & then
        assertThatThrownBy(() -> memberService.clearZone(memberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.ALREADY_NON_RESIDENT);
        assertThat(redisTemplate.hasKey("member:zone-change-cooldown:" + memberId)).isFalse();
    }

    @Test
    @DisplayName("등록 동네 변경 후 30일 이내에 서울 비거주로 변경하면 ZONE_CHANGE_COOLDOWN 예외가 발생하고 DB의 zone_id가 유지된다.")
    void clearZone_withinCooldown_throwsZoneChangeCooldownWithoutUpdatingDb() {
        // given
        CurrentLocation gangnamLocation = insertGangnamLocation();
        Long memberId = insertMember("visitor@example.com", "서울방문객");
        memberService.changeZone(memberId, gangnamLocation.zone());

        // when & then
        assertThatThrownBy(() -> memberService.clearZone(memberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.ZONE_CHANGE_COOLDOWN);
        assertThat(findMemberZoneId(memberId)).isEqualTo(gangnamLocation.zone().getZoneId());
    }

    @Test
    @DisplayName("존재하지 않는 회원 ID로 서울 비거주 변경을 요청하면 NOT_FOUND 예외가 발생한다.")
    void clearZone_nonExistingMember_throwsNotFound() {
        // given
        Long nonExistingMemberId = 999L;

        // when & then
        assertThatThrownBy(() -> memberService.clearZone(nonExistingMemberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 서울 비거주 변경을 요청하면 INACTIVE_MEMBER 예외가 발생한다.")
    void clearZone_inactiveMember_throwsInactiveMember() {
        // given
        Long gangnamZoneId = insertGangnamZone();
        Long memberId = insertMember(
                "withdrawn@example.com", "탈퇴유저", "/images/default-profile.png",
                LocalDate.of(1998, 5, 10), Gender.MALE, gangnamZoneId, "INACTIVE"
        );

        // when & then
        assertThatThrownBy(() -> memberService.clearZone(memberId))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    private OffsetDateTime fixedNow() {
        return OffsetDateTime.ofInstant(FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);
    }

    private Long findMemberZoneId(Long memberId) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM member WHERE member_id = ?", Long.class, memberId);
    }

    private String validImageUrl(String extension) {
        return storageProperties.publicUrl() + "/" + storageProperties.bucket() + "/" + UUID.randomUUID() + "." + extension;
    }

    private CurrentLocation insertGangnamLocation() {
        insertGangnamZone();
        Zone gangnamZone = zoneService.verifyZone(GANGNAM_LAT, GANGNAM_LNG);
        return new CurrentLocation(GANGNAM_LAT, GANGNAM_LNG, gangnamZone);
    }

    private Long insertGangnamZone() {
        return insertZone(
                "강남구",
                "MULTIPOLYGON(((127.00 37.45, 127.10 37.45, 127.10 37.55, 127.00 37.55, 127.00 37.45)))"
        );
    }

    private Long insertMapoZone() {
        return insertZone(
                "마포구",
                "MULTIPOLYGON(((126.85 37.52, 126.95 37.52, 126.95 37.60, 126.85 37.60, 126.85 37.52)))"
        );
    }

    private Long insertZone(String zoneName, String wkt) {
        String sql = "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))";
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, zoneName);
            ps.setString(2, wkt);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Long insertMember(String email, String nickname) {
        return insertMember(
                email,
                nickname,
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "ACTIVE"
        );
    }

    private Long insertMemberWithRawPassword(String email, String nickname, String rawPassword) {
        return insertMemberWithEncodedPassword(
                email,
                nickname,
                passwordEncoder.encode(rawPassword),
                "/images/default-profile.png",
                LocalDate.of(1998, 5, 10),
                Gender.MALE,
                null,
                "ACTIVE"
        );
    }

    private Long insertMember(
            String email,
            String nickname,
            String profileImageUrl,
            LocalDate birthDate,
            Gender gender,
            Long zoneId,
            String status
    ) {
        return insertMemberWithEncodedPassword(
                email,
                nickname,
                "$2a$10$encodedPassword",
                profileImageUrl,
                birthDate,
                gender,
                zoneId,
                status
        );
    }

    private Long insertMemberWithEncodedPassword(
            String email,
            String nickname,
            String encodedPassword,
            String profileImageUrl,
            LocalDate birthDate,
            Gender gender,
            Long zoneId,
            String status
    ) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, email);
            ps.setString(2, nickname);
            ps.setString(3, encodedPassword);
            ps.setString(4, profileImageUrl);
            ps.setObject(5, birthDate);
            ps.setString(6, gender.name());
            ps.setObject(7, zoneId);
            ps.setString(8, status);
            ps.setObject(9, now);
            ps.setObject(10, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private Long insertPost(Long writerId, Long zoneId) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                                  status, created_at, updated_at)
                VALUES (?, 'RESIDENT', ?, '게시글 본문', 37.4981, 127.0285, 'ACTIVE', ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setLong(1, writerId);
            ps.setLong(2, zoneId);
            ps.setObject(3, now);
            ps.setObject(4, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }

    private void insertPostLike(Long postId, Long memberId) {
        jdbcTemplate.update(
                "INSERT INTO post_like (post_id, member_id, created_at) VALUES (?, ?, ?)",
                postId, memberId, LocalDateTime.now()
        );
    }
}
