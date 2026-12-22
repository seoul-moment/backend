package com.momentseoul.momentseoul.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.AiBriefing;
import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class AiBriefingRepositoryTest {

    private static final AiBriefing BRIEFING = new AiBriefing("카페 이야기가 많아요.", LocalDateTime.of(2026, 12, 12, 9, 0));

    private final AiBriefingRepository aiBriefingRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("브리핑을 저장하면 같은 내용으로 다시 조회할 수 있고 TTL이 설정된다.")
    void save_briefing_isStoredWithTtl() {
        // given
        Duration ttl = Duration.ofMinutes(30);

        // when
        aiBriefingRepository.save(1L, BRIEFING, ttl);

        // then
        assertThat(aiBriefingRepository.findByZoneId(1L)).contains(BRIEFING);
        assertThat(redisTemplate.getExpire("ai:briefing:1", TimeUnit.SECONDS))
                .isPositive()
                .isLessThanOrEqualTo(ttl.toSeconds());
    }

    @Test
    @DisplayName("다른 Zone의 브리핑만 저장되어 있으면 빈 값을 반환한다.")
    void findByZoneId_otherZoneBriefing_returnsEmpty() {
        // given
        aiBriefingRepository.save(1L, BRIEFING, Duration.ofMinutes(30));

        // when & then
        assertThat(aiBriefingRepository.findByZoneId(2L)).isEmpty();
    }
}
