package com.momentseoul.momentseoul.member.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.ServiceTest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullAndEmptySource;
import org.junit.jupiter.params.provider.ValueSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

@ServiceTest
@RequiredArgsConstructor
class MemberServiceTest {

    private final MemberService memberService;
    private final JdbcTemplate jdbcTemplate;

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

    private Long insertMember(String email, String nickname) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, 'ACTIVE', ?, ?)
                """;
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            ps.setString(1, email);
            ps.setString(2, nickname);
            ps.setString(3, "$2a$10$encodedPassword");
            ps.setString(4, "/images/default-profile.png");
            ps.setString(5, "1998-05-10");
            ps.setString(6, "MALE");
            ps.setObject(7, now);
            ps.setObject(8, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
