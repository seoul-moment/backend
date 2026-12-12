package com.momentseoul.momentseoul.auth.jwt;

import com.momentseoul.momentseoul.auth.infrastructure.AccessTokenBlacklistRepository;
import java.nio.charset.StandardCharsets;
import java.time.Clock;
import java.time.Duration;
import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.context.annotation.Primary;
import org.springframework.security.oauth2.core.DelegatingOAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2Error;
import org.springframework.security.oauth2.core.OAuth2TokenValidator;
import org.springframework.security.oauth2.core.OAuth2TokenValidatorResult;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtTimestampValidator;
import org.springframework.security.oauth2.jwt.NimbusJwtDecoder;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;

@Configuration
public class JwtConfig {

    private final SecretKey secretKey;

    public JwtConfig(JwtProperties jwtProperties) {
        this.secretKey = new SecretKeySpec(
                jwtProperties.secret().getBytes(StandardCharsets.UTF_8),
                "HmacSHA256"
        );
    }

    @Bean
    public JwtEncoder jwtEncoder() {
        return NimbusJwtEncoder.withSecretKey(secretKey).build();
    }

    @Bean
    @Primary
    public JwtDecoder jwtDecoder(
            AccessTokenBlacklistRepository blacklistRepository,
            Clock clock
    ) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestampValidator(clock),
                subjectValidator(),
                tokenTypeValidator(TokenType.ACCESS),
                jtiValidator(),
                blacklistValidator(blacklistRepository)
        ));
        return decoder;
    }

    @Bean("refreshJwtDecoder")
    public JwtDecoder refreshJwtDecoder(Clock clock) {
        NimbusJwtDecoder decoder = NimbusJwtDecoder.withSecretKey(secretKey)
                .macAlgorithm(MacAlgorithm.HS256)
                .build();

        decoder.setJwtValidator(new DelegatingOAuth2TokenValidator<>(
                timestampValidator(clock),
                subjectValidator(),
                tokenTypeValidator(TokenType.REFRESH),
                jtiValidator()
        ));
        return decoder;
    }

    private JwtTimestampValidator timestampValidator(Clock clock) {
        JwtTimestampValidator validator = new JwtTimestampValidator(Duration.ZERO);
        validator.setClock(clock);
        return validator;
    }

    private OAuth2TokenValidator<Jwt> subjectValidator() {
        return jwt -> {
            String subject = jwt.getSubject();
            if (subject == null || subject.isBlank()) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "토큰의 subject가 누락되었습니다.", null));
            }
            try {
                if (Long.parseLong(subject) <= 0) {
                    return OAuth2TokenValidatorResult.failure(
                            new OAuth2Error("invalid_token", "토큰의 subject가 올바르지 않습니다.", null));
                }
            } catch (NumberFormatException e) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "토큰의 subject가 숫자 형식이 아닙니다.", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    private OAuth2TokenValidator<Jwt> tokenTypeValidator(TokenType expectedType) {
        return jwt -> {
            if (!expectedType.name().equals(jwt.getClaimAsString("type"))) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", expectedType.name() + " 토큰이 아닙니다.", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    private OAuth2TokenValidator<Jwt> jtiValidator() {
        return jwt -> {
            String jti = jwt.getId();
            if (jti == null || jti.isBlank()) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "토큰 식별자(jti)가 누락되었습니다.", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }

    private OAuth2TokenValidator<Jwt> blacklistValidator(AccessTokenBlacklistRepository blacklistRepository) {
        return jwt -> {
            if (blacklistRepository.isBlacklisted(jwt.getId())) {
                return OAuth2TokenValidatorResult.failure(
                        new OAuth2Error("invalid_token", "로그아웃되었거나 무효화된 토큰입니다.", null));
            }
            return OAuth2TokenValidatorResult.success();
        };
    }
}
