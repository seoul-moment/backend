package com.momentseoul.momentseoul.auth.util;

import com.momentseoul.momentseoul.auth.jwt.JwtProperties;
import com.momentseoul.momentseoul.auth.jwt.TokenType;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.UUID;
import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.BadJwtException;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.stereotype.Component;

@Component
public class JwtTokenProvider {

    private final JwtEncoder jwtEncoder;
    private final JwtDecoder jwtDecoder;
    private final JwtDecoder refreshJwtDecoder;
    private final JwtProperties jwtProperties;
    private final Clock clock;

    public JwtTokenProvider(
            JwtEncoder jwtEncoder,
            JwtDecoder jwtDecoder,
            @Qualifier("refreshJwtDecoder") JwtDecoder refreshJwtDecoder,
            JwtProperties jwtProperties,
            Clock clock
    ) {
        this.jwtEncoder = jwtEncoder;
        this.jwtDecoder = jwtDecoder;
        this.refreshJwtDecoder = refreshJwtDecoder;
        this.jwtProperties = jwtProperties;
        this.clock = clock;
    }

    public String issueAccessToken(Long memberId) {
        return issue(memberId, TokenType.ACCESS, jwtProperties.accessTokenValidity());
    }

    public String issueRefreshToken(Long memberId) {
        return issue(memberId, TokenType.REFRESH, jwtProperties.refreshTokenValidity());
    }

    public Jwt decodeAccessToken(String token) {
        validateNotBlank(token);
        return jwtDecoder.decode(token);
    }

    public Jwt decodeRefreshToken(String token) {
        validateNotBlank(token);
        return refreshJwtDecoder.decode(token);
    }

    public Long extractMemberId(Jwt jwt) {
        return Long.parseLong(jwt.getSubject());
    }

    public Duration getRemainingValidity(Jwt jwt) {
        Instant expiresAt = jwt.getExpiresAt();
        if (expiresAt == null) {
            return Duration.ZERO;
        }
        Duration remaining = Duration.between(clock.instant(), expiresAt);
        return remaining.isNegative() ? Duration.ZERO : remaining;
    }

    private String issue(Long memberId, TokenType tokenType, Duration validity) {
        if (memberId == null) {
            throw new IllegalArgumentException("memberId는 null일 수 없습니다.");
        }

        Instant now = clock.instant();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .id(UUID.randomUUID().toString())
                .subject(String.valueOf(memberId))
                .claim("type", tokenType.name())
                .issuedAt(now)
                .expiresAt(now.plus(validity))
                .build();
        return jwtEncoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();
    }

    private void validateNotBlank(String token) {
        if (token == null || token.isBlank()) {
            throw new BadJwtException("토큰이 비어 있습니다.");
        }
    }
}
