package com.momentseoul.momentseoul.auth.util;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.TestcontainersConfiguration;
import com.momentseoul.momentseoul.auth.infrastructure.AccessTokenBlacklistRepository;
import com.momentseoul.momentseoul.auth.jwt.JwtProperties;
import com.momentseoul.momentseoul.auth.jwt.TokenType;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.nimbusds.jwt.SignedJWT;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.JwtException;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@SpringBootTest
@Import({TestcontainersConfiguration.class, FixedClockTestConfiguration.class})
class JwtTokenProviderTest {

    @Autowired
    private JwtTokenProvider jwtTokenProvider;

    @Autowired
    private JwtEncoder jwtEncoder;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private AccessTokenBlacklistRepository blacklistRepository;

    @Autowired
    private StringRedisTemplate redisTemplate;

    private final List<String> createdKeys = new ArrayList<>();

    @AfterEach
    void tearDown() {
        if (!createdKeys.isEmpty()) {
            redisTemplate.delete(createdKeys);
            createdKeys.clear();
        }
    }

    @Test
    @DisplayName("Access Token을 발급하면 HS256 서명과 회원 ID, ACCESS 타입, 30분 만료 시각이 담긴다.")
    void issueAccessToken_validMemberId_containsExpectedClaims() throws Exception {
        // given
        Instant expectedExpiresAt = FixedClockTestConfiguration.FIXED_INSTANT
                .plus(jwtProperties.accessTokenValidity());

        // when
        String token = jwtTokenProvider.issueAccessToken(42L);
        SignedJWT signedJwt = SignedJWT.parse(token);
        Jwt decoded = jwtTokenProvider.decodeAccessToken(token);

        // then
        assertThat(signedJwt.getHeader().getAlgorithm().getName()).isEqualTo("HS256");
        assertThat(jwtTokenProvider.extractMemberId(decoded)).isEqualTo(42L);
        assertThat(decoded.getClaimAsString("type")).isEqualTo(TokenType.ACCESS.name());
        assertThat(decoded.getId()).isNotBlank();
        assertThat(decoded.getIssuedAt()).isEqualTo(FixedClockTestConfiguration.FIXED_INSTANT);
        assertThat(decoded.getExpiresAt()).isEqualTo(expectedExpiresAt);
    }

    @Test
    @DisplayName("Refresh Token을 발급하면 회원 ID, REFRESH 타입, 14일 만료 시각이 담긴다.")
    void issueRefreshToken_validMemberId_containsExpectedClaims() {
        // given
        Instant expectedExpiresAt = FixedClockTestConfiguration.FIXED_INSTANT
                .plus(jwtProperties.refreshTokenValidity());

        // when
        String token = jwtTokenProvider.issueRefreshToken(42L);
        Jwt decoded = jwtTokenProvider.decodeRefreshToken(token);

        // then
        assertThat(jwtTokenProvider.extractMemberId(decoded)).isEqualTo(42L);
        assertThat(decoded.getClaimAsString("type")).isEqualTo(TokenType.REFRESH.name());
        assertThat(decoded.getId()).isNotBlank();
        assertThat(decoded.getIssuedAt()).isEqualTo(FixedClockTestConfiguration.FIXED_INSTANT);
        assertThat(decoded.getExpiresAt()).isEqualTo(expectedExpiresAt);
    }

    @Test
    @DisplayName("같은 시각에 발급한 두 토큰은 서로 다른 고유 jti를 가진다.")
    void issueAccessToken_sameInstant_generatesUniqueJti() {
        // given & when
        Jwt first = jwtTokenProvider.decodeAccessToken(jwtTokenProvider.issueAccessToken(1L));
        Jwt second = jwtTokenProvider.decodeAccessToken(jwtTokenProvider.issueAccessToken(1L));

        // then
        assertThat(first.getId()).isNotEqualTo(second.getId());
    }

    @Test
    @DisplayName("Refresh Token을 Access Token 디코더로 검증하면 JwtException이 발생한다.")
    void decodeAccessToken_refreshToken_throwsJwtException() {
        // given
        String refreshToken = jwtTokenProvider.issueRefreshToken(1L);

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(refreshToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Access Token을 Refresh Token 디코더로 검증하면 JwtException이 발생한다.")
    void decodeRefreshToken_accessToken_throwsJwtException() {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeRefreshToken(accessToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("만료 시각이 10초 지난 토큰을 검증하면 허용 오차 없이 즉시 JwtException이 발생한다.")
    void decodeAccessToken_expiredToken_throwsJwtException() {
        // given
        Instant expiredAt = FixedClockTestConfiguration.FIXED_INSTANT.minus(Duration.ofSeconds(10));
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("expired-jti")
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(expiredAt.minus(Duration.ofMinutes(30)))
                .expiresAt(expiredAt)
                .build();
        String expiredToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(expiredToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("subject가 숫자 형식이 아닌 토큰을 검증하면 JwtException이 발생한다.")
    void decodeAccessToken_nonNumericSubject_throwsJwtException() {
        // given
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("invalid-sub-jti")
                .subject("not-a-number")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(FixedClockTestConfiguration.FIXED_INSTANT)
                .expiresAt(FixedClockTestConfiguration.FIXED_INSTANT.plus(Duration.ofMinutes(30)))
                .build();
        String invalidSubToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(invalidSubToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("jti가 누락된 토큰을 검증하면 JwtException이 발생한다.")
    void decodeAccessToken_missingJti_throwsJwtException() {
        // given
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(FixedClockTestConfiguration.FIXED_INSTANT)
                .expiresAt(FixedClockTestConfiguration.FIXED_INSTANT.plus(Duration.ofMinutes(30)))
                .build();
        String missingJtiToken = jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(missingJtiToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("다른 시크릿 키로 서명된 토큰을 검증하면 JwtException이 발생한다.")
    void decodeAccessToken_tamperedSignature_throwsJwtException() {
        // given
        SecretKeySpec otherKey = new SecretKeySpec(
                "another-secret-key-for-signature-tamper-test-32-bytes".getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
        JwtEncoder otherEncoder = NimbusJwtEncoder.withSecretKey(otherKey).build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id("tampered-jti")
                .subject("1")
                .claim("type", TokenType.ACCESS.name())
                .issuedAt(FixedClockTestConfiguration.FIXED_INSTANT)
                .expiresAt(FixedClockTestConfiguration.FIXED_INSTANT.plus(Duration.ofMinutes(30)))
                .build();
        String tamperedToken = otherEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(tamperedToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("Redis 블랙리스트에 등록된 Access Token을 검증하면 JwtException이 발생한다.")
    void decodeAccessToken_blacklistedToken_throwsJwtException() {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(10L);
        Jwt decoded = jwtTokenProvider.decodeAccessToken(accessToken);
        blacklistRepository.blacklist(decoded.getId(), Duration.ofMinutes(5));
        createdKeys.add("access-token:blacklist:" + decoded.getId());

        // when & then
        assertThatThrownBy(() -> jwtTokenProvider.decodeAccessToken(accessToken))
                .isInstanceOf(JwtException.class);
    }

    @Test
    @DisplayName("유효한 Access Token의 잔여 유효 시간을 Clock 기준으로 계산한다.")
    void getRemainingValidity_validAccessToken_returnsAccessTokenValidity() {
        // given
        String token = jwtTokenProvider.issueAccessToken(1L);
        Jwt decoded = jwtTokenProvider.decodeAccessToken(token);

        // when
        Duration remaining = jwtTokenProvider.getRemainingValidity(decoded);

        // then
        assertThat(remaining).isEqualTo(jwtProperties.accessTokenValidity());
    }

    @Test
    @DisplayName("시크릿 키가 32바이트 미만이면 JwtProperties 생성 시 예외가 발생한다.")
    void jwtProperties_shortSecret_throwsIllegalArgumentException() {
        // given
        String shortSecret = "too-short";

        // when & then
        assertThatThrownBy(() -> new JwtProperties(shortSecret, Duration.ofMinutes(30), Duration.ofDays(14)))
                .isInstanceOf(IllegalArgumentException.class);
    }
}
