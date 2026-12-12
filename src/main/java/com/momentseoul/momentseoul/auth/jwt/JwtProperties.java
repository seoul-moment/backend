package com.momentseoul.momentseoul.auth.jwt;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import org.springframework.boot.context.properties.ConfigurationProperties;

@ConfigurationProperties("jwt")
public record JwtProperties(
        String secret,
        Duration accessTokenValidity,
        Duration refreshTokenValidity
) {

    public JwtProperties {
        validateSecret(secret);
        validateValidity(accessTokenValidity, "accessTokenValidity");
        validateValidity(refreshTokenValidity, "refreshTokenValidity");
    }

    private static void validateSecret(String secret) {
        if (secret == null || secret.isBlank() || secret.getBytes(StandardCharsets.UTF_8).length < 32) {
            throw new IllegalArgumentException("JWT 시크릿 키는 최소 32바이트 이상이어야 합니다.");
        }
    }

    private static void validateValidity(Duration validity, String fieldName) {
        if (validity == null || validity.isZero() || validity.isNegative()) {
            throw new IllegalArgumentException(fieldName + " 값은 0보다 커야 합니다.");
        }
    }
}
