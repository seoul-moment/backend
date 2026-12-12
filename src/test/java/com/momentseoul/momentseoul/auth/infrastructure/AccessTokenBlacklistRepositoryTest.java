package com.momentseoul.momentseoul.auth.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.TestcontainersConfiguration;
import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.concurrent.TimeUnit;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.context.annotation.Import;
import org.springframework.data.redis.core.StringRedisTemplate;

@SpringBootTest
@Import(TestcontainersConfiguration.class)
class AccessTokenBlacklistRepositoryTest {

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
    @DisplayName("토큰 jti를 TTL과 함께 블랙리스트에 등록하면 Redis에 저장되고 조회 시 true를 반환한다.")
    void blacklist_validJtiAndTtl_persistsInRedisWithTtl() {
        // given
        String jti = UUID.randomUUID().toString();
        String redisKey = "access-token:blacklist:" + jti;
        createdKeys.add(redisKey);

        // when
        blacklistRepository.blacklist(jti, Duration.ofMinutes(5));

        // then
        assertThat(blacklistRepository.isBlacklisted(jti)).isTrue();
        assertThat(redisTemplate.hasKey(redisKey)).isTrue();
        Long ttl = redisTemplate.getExpire(redisKey, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(300L);
    }

    @Test
    @DisplayName("블랙리스트에 등록되지 않은 jti를 조회하면 false를 반환한다.")
    void isBlacklisted_unregisteredJti_returnsFalse() {
        // given
        String unregisteredJti = UUID.randomUUID().toString();

        // when
        boolean blacklisted = blacklistRepository.isBlacklisted(unregisteredJti);

        // then
        assertThat(blacklisted).isFalse();
    }

    @Test
    @DisplayName("TTL이 0 이하이면 Redis 블랙리스트에 키를 저장하지 않는다.")
    void blacklist_nonPositiveTtl_doesNotStoreInRedis() {
        // given
        String jti = UUID.randomUUID().toString();
        String redisKey = "access-token:blacklist:" + jti;
        createdKeys.add(redisKey);

        // when
        blacklistRepository.blacklist(jti, Duration.ZERO);

        // then
        assertThat(blacklistRepository.isBlacklisted(jti)).isFalse();
        assertThat(redisTemplate.hasKey(redisKey)).isFalse();
    }
}
