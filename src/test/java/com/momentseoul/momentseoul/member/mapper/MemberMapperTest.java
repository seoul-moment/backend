package com.momentseoul.momentseoul.member.mapper;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.support.RepositoryTest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

@RepositoryTest
@RequiredArgsConstructor
class MemberMapperTest {

    private final MemberMapper memberMapper;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("DB에 동일한 이메일이 존재하면 existsByEmail이 true를 반환한다.")
    void existsByEmail_existingEmail_returnsTrue() {
        // given
        insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("DB에 동일한 이메일이 존재하지 않으면 existsByEmail이 false를 반환한다.")
    void existsByEmail_nonExistingEmail_returnsFalse() {
        // given
        insertMember("other@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("탈퇴 처리되어 이메일이 익명화된 회원의 이전 이메일은 existsByEmail이 false를 반환한다.")
    void existsByEmail_withdrawnMemberOriginalEmail_returnsFalse() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");
        jdbcTemplate.update(
                "UPDATE member SET email = ?, nickname = ?, status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                "withdrawn_" + memberId, "withdrawn_" + memberId, memberId
        );

        // when
        boolean exists = memberMapper.existsByEmail("user@example.com");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("DB에 동일한 닉네임이 존재하면 existsByNickname이 true를 반환한다.")
    void existsByNickname_existingNickname_returnsTrue() {
        // given
        insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNickname("모먼트유저");

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("DB에 동일한 닉네임이 존재하지 않으면 existsByNickname이 false를 반환한다.")
    void existsByNickname_nonExistingNickname_returnsFalse() {
        // given
        insertMember("user@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNickname("모먼트유저");

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("본인의 현재 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 false를 반환한다.")
    void existsByNicknameAndMemberIdNot_ownCurrentNickname_returnsFalse() {
        // given
        Long memberId = insertMember("user@example.com", "모먼트유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("모먼트유저", memberId);

        // then
        assertThat(exists).isFalse();
    }

    @Test
    @DisplayName("다른 회원이 사용 중인 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 true를 반환한다.")
    void existsByNicknameAndMemberIdNot_otherMemberNickname_returnsTrue() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임", "ACTIVE");
        insertMember("other@example.com", "다른유저", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("다른유저", memberId);

        // then
        assertThat(exists).isTrue();
    }

    @Test
    @DisplayName("아무도 사용하지 않는 닉네임을 본인 memberId 제외 조건으로 조회하면 existsByNicknameAndMemberIdNot이 false를 반환한다.")
    void existsByNicknameAndMemberIdNot_unusedNickname_returnsFalse() {
        // given
        Long memberId = insertMember("me@example.com", "내닉네임", "ACTIVE");

        // when
        boolean exists = memberMapper.existsByNicknameAndMemberIdNot("새닉네임", memberId);

        // then
        assertThat(exists).isFalse();
    }

    private Long insertMember(String email, String nickname, String status) {
        LocalDateTime now = LocalDateTime.now();
        String sql = """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, NULL, ?, ?, ?)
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
            ps.setString(7, status);
            ps.setObject(8, now);
            ps.setObject(9, now);
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
