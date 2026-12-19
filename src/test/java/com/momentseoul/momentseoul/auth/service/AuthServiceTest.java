package com.momentseoul.momentseoul.auth.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.auth.controller.dto.response.LoginResponse;
import com.momentseoul.momentseoul.auth.controller.dto.response.TokenReissueResponse;
import com.momentseoul.momentseoul.auth.jwt.TokenType;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.Duration;
import java.time.Instant;
import java.time.LocalDateTime;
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
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;

@ServiceTest
@RequiredArgsConstructor
class AuthServiceTest {

    private static final String EMAIL = "user@example.com";
    private static final String RAW_PASSWORD = "password1234";

    private final AuthService authService;
    private final JwtTokenProvider jwtTokenProvider;
    private final PasswordEncoder passwordEncoder;
    private final JdbcTemplate jdbcTemplate;
    private final StringRedisTemplate redisTemplate;
    private final JwtEncoder jwtEncoder;

    @Test
    @DisplayName("올바른 이메일과 비밀번호로 로그인하면 해당 회원의 Access Token과 Refresh Token을 발급한다.")
    void login_validCredentials_issuesTokensForMember() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);

        // when
        LoginResponse response = authService.login(EMAIL, RAW_PASSWORD);

        // then
        Jwt accessToken = jwtTokenProvider.decodeAccessToken(response.accessToken());
        Jwt refreshToken = jwtTokenProvider.decodeRefreshToken(response.refreshToken());
        assertThat(jwtTokenProvider.extractMemberId(accessToken)).isEqualTo(memberId);
        assertThat(jwtTokenProvider.extractMemberId(refreshToken)).isEqualTo(memberId);
    }

    @Test
    @DisplayName("로그인에 성공하면 발급한 Refresh Token을 14일 TTL로 Redis에 저장한다.")
    void login_validCredentials_savesRefreshTokenInRedis() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);

        // when
        LoginResponse response = authService.login(EMAIL, RAW_PASSWORD);

        // then
        String redisKey = "refresh-token:" + memberId;
        assertThat(redisTemplate.opsForValue().get(redisKey)).isEqualTo(response.refreshToken());
        Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(14L * 24 * 60 * 60);
    }

    @Test
    @DisplayName("같은 회원이 다시 로그인하면 Redis의 Refresh Token이 새 토큰으로 교체된다.")
    void login_twice_overwritesRefreshToken() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse first = authService.login(EMAIL, RAW_PASSWORD);

        // when
        LoginResponse second = authService.login(EMAIL, RAW_PASSWORD);

        // then
        assertThat(second.refreshToken()).isNotEqualTo(first.refreshToken());
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId))
                .isEqualTo(second.refreshToken());
    }

    @Test
    @DisplayName("존재하지 않는 이메일로 로그인하면 INVALID_CREDENTIALS 예외가 발생한다.")
    void login_nonExistingEmail_throwsInvalidCredentials() {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.login("unknown@example.com", RAW_PASSWORD))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("비밀번호가 일치하지 않으면 INVALID_CREDENTIALS 예외가 발생하고 Refresh Token을 저장하지 않는다.")
    void login_wrongPassword_throwsInvalidCredentials() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.login(EMAIL, "wrongPassword"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_CREDENTIALS);
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
    }

    @Test
    @DisplayName("탈퇴한 회원이 로그인하면 INVALID_CREDENTIALS 예외가 발생한다.")
    void login_inactiveMember_throwsInvalidCredentials() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        jdbcTemplate.update(
                "UPDATE member SET status = 'INACTIVE', deleted_at = NOW() WHERE member_id = ?",
                memberId
        );

        // when & then
        assertThatThrownBy(() -> authService.login(EMAIL, RAW_PASSWORD))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_CREDENTIALS);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    @DisplayName("이메일이 비어 있으면 INVALID_CREDENTIALS 예외가 발생한다.")
    void login_blankEmail_throwsInvalidCredentials(String email) {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.login(email, RAW_PASSWORD))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_CREDENTIALS);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" "})
    @DisplayName("비밀번호가 비어 있으면 INVALID_CREDENTIALS 예외가 발생한다.")
    void login_blankPassword_throwsInvalidCredentials(String password) {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.login(EMAIL, password))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INVALID_CREDENTIALS);
    }

    @Test
    @DisplayName("유효한 Refresh Token으로 재발급하면 같은 회원의 새 Access Token과 새 Refresh Token을 발급한다.")
    void reissue_validRefreshToken_issuesNewTokensForMember() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse login = authService.login(EMAIL, RAW_PASSWORD);

        // when
        TokenReissueResponse response = authService.reissue(login.refreshToken());

        // then
        assertThat(response.refreshToken()).isNotEqualTo(login.refreshToken());
        Jwt accessToken = jwtTokenProvider.decodeAccessToken(response.accessToken());
        Jwt refreshToken = jwtTokenProvider.decodeRefreshToken(response.refreshToken());
        assertThat(jwtTokenProvider.extractMemberId(accessToken)).isEqualTo(memberId);
        assertThat(jwtTokenProvider.extractMemberId(refreshToken)).isEqualTo(memberId);
    }

    @Test
    @DisplayName("재발급에 성공하면 Redis의 Refresh Token이 새 토큰으로 교체된다.")
    void reissue_validRefreshToken_replacesRefreshTokenInRedis() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse login = authService.login(EMAIL, RAW_PASSWORD);

        // when
        TokenReissueResponse response = authService.reissue(login.refreshToken());

        // then
        String redisKey = "refresh-token:" + memberId;
        assertThat(redisTemplate.opsForValue().get(redisKey)).isEqualTo(response.refreshToken());
        Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(14L * 24 * 60 * 60);
    }

    @Test
    @DisplayName("이미 재발급에 사용된 Refresh Token으로 다시 재발급하면 UNAUTHORIZED 예외가 발생하고 Redis 값은 유지된다.")
    void reissue_alreadyUsedRefreshToken_throwsUnauthorized() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse login = authService.login(EMAIL, RAW_PASSWORD);
        TokenReissueResponse reissued = authService.reissue(login.refreshToken());

        // when & then
        assertThatThrownBy(() -> authService.reissue(login.refreshToken()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.UNAUTHORIZED);
        assertThat(redisTemplate.opsForValue().get("refresh-token:" + memberId))
                .isEqualTo(reissued.refreshToken());
    }

    @Test
    @DisplayName("로그아웃으로 Redis에서 삭제된 Refresh Token으로 재발급하면 UNAUTHORIZED 예외가 발생한다.")
    void reissue_loggedOutRefreshToken_throwsUnauthorized() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse login = authService.login(EMAIL, RAW_PASSWORD);
        authService.logout(memberId, UUID.randomUUID().toString(), Duration.ofMinutes(10));

        // when & then
        assertThatThrownBy(() -> authService.reissue(login.refreshToken()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.UNAUTHORIZED);
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
    }

    @Test
    @DisplayName("Access Token으로 재발급을 요청하면 UNAUTHORIZED 예외가 발생한다.")
    void reissue_accessToken_throwsUnauthorized() {
        // given
        insertMember(EMAIL, RAW_PASSWORD);
        LoginResponse login = authService.login(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.reissue(login.accessToken()))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.UNAUTHORIZED);
    }

    @Test
    @DisplayName("만료된 Refresh Token으로 재발급을 요청하면 UNAUTHORIZED 예외가 발생한다.")
    void reissue_expiredRefreshToken_throwsUnauthorized() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        Instant expiredAt = FixedClockTestConfiguration.FIXED_INSTANT.minusSeconds(10);
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .claim("type", TokenType.REFRESH.name())
                .issuedAt(expiredAt.minus(Duration.ofDays(14)))
                .expiresAt(expiredAt)
                .build();
        String expiredToken = jwtEncoder.encode(
                JwtEncoderParameters.from(JwsHeader.with(MacAlgorithm.HS256).build(), claims)).getTokenValue();
        redisTemplate.opsForValue().set("refresh-token:" + memberId, expiredToken);

        // when & then
        assertThatThrownBy(() -> authService.reissue(expiredToken))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.UNAUTHORIZED);
    }

    @ParameterizedTest
    @NullAndEmptySource
    @ValueSource(strings = {" ", "malformed-token"})
    @DisplayName("비어 있거나 형식이 잘못된 Refresh Token으로 재발급을 요청하면 UNAUTHORIZED 예외가 발생한다.")
    void reissue_blankOrMalformedToken_throwsUnauthorized(String refreshToken) {
        // given
        insertMember(EMAIL, RAW_PASSWORD);

        // when & then
        assertThatThrownBy(() -> authService.reissue(refreshToken))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(CommonError.UNAUTHORIZED);
    }

    @Test
    @DisplayName("로그아웃하면 Redis에 저장된 회원의 Refresh Token이 삭제된다.")
    void logout_loggedInMember_deletesRefreshToken() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        authService.login(EMAIL, RAW_PASSWORD);

        // when
        authService.logout(memberId, UUID.randomUUID().toString(), Duration.ofMinutes(10));

        // then
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
    }

    @Test
    @DisplayName("로그아웃하면 Access Token의 jti가 남은 만료 시간만큼 블랙리스트에 등록된다.")
    void logout_loggedInMember_blacklistsAccessTokenWithRemainingTtl() {
        // given
        Long memberId = insertMember(EMAIL, RAW_PASSWORD);
        String jti = UUID.randomUUID().toString();

        // when
        authService.logout(memberId, jti, Duration.ofMinutes(10));

        // then
        String blacklistKey = "access-token:blacklist:" + jti;
        assertThat(redisTemplate.hasKey(blacklistKey)).isTrue();
        Long ttl = redisTemplate.getExpire(blacklistKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(600L);
    }

    private Long insertMember(String email, String rawPassword) {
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
            ps.setString(2, "모먼트유저");
            ps.setString(3, passwordEncoder.encode(rawPassword));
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
