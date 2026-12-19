package com.momentseoul.momentseoul.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class RefreshTokenRepositoryTest {

    private final RefreshTokenRepository refreshTokenRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("Refresh Token을 TTL과 함께 저장하면 회원 ID 키로 Redis에 저장된다.")
    void save_validToken_persistsInRedisWithTtl() {
        // given
        Long memberId = 1L;

        // when
        refreshTokenRepository.save(memberId, "refresh-token-value", Duration.ofDays(14));

        // then
        String redisKey = "refresh-token:" + memberId;
        assertThat(redisTemplate.opsForValue().get(redisKey)).isEqualTo("refresh-token-value");
        Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(Duration.ofDays(14).toSeconds());
    }

    @Test
    @DisplayName("같은 회원의 Refresh Token을 다시 저장하면 기존 토큰을 덮어쓴다.")
    void save_existingMember_overwritesPreviousToken() {
        // given
        Long memberId = 1L;
        refreshTokenRepository.save(memberId, "old-refresh-token", Duration.ofDays(14));

        // when
        refreshTokenRepository.save(memberId, "new-refresh-token", Duration.ofDays(14));

        // then
        assertThat(refreshTokenRepository.findByMemberId(memberId)).contains("new-refresh-token");
    }

    @Test
    @DisplayName("저장된 Refresh Token이 없는 회원을 조회하면 빈 Optional을 반환한다.")
    void findByMemberId_noToken_returnsEmpty() {
        // given
        Long memberId = 999L;

        // when
        Optional<String> result = refreshTokenRepository.findByMemberId(memberId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("회원의 Refresh Token을 삭제하면 Redis에서 해당 키가 제거된다.")
    void deleteByMemberId_existingToken_removesFromRedis() {
        // given
        Long memberId = 1L;
        refreshTokenRepository.save(memberId, "refresh-token-value", Duration.ofDays(14));

        // when
        refreshTokenRepository.deleteByMemberId(memberId);

        // then
        assertThat(redisTemplate.hasKey("refresh-token:" + memberId)).isFalse();
    }
}
