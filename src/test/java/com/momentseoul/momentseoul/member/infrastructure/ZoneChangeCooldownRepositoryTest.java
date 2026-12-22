package com.momentseoul.momentseoul.member.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Optional;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class ZoneChangeCooldownRepositoryTest {

    private final ZoneChangeCooldownRepository zoneChangeCooldownRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("변경 제한 기록이 없는 회원에게 저장하면 true를 반환하고 Redis에 변경 가능 일시가 TTL과 함께 저장된다.")
    void saveIfAbsent_noCooldown_savesAvailableAtWithTtl() {
        // given
        Long memberId = 1L;
        OffsetDateTime availableAt = OffsetDateTime.of(2027, 1, 11, 9, 0, 0, 0, ZoneOffset.ofHours(9));

        // when
        boolean saved = zoneChangeCooldownRepository.saveIfAbsent(memberId, availableAt, Duration.ofDays(30));

        // then
        assertThat(saved).isTrue();
        assertThat(zoneChangeCooldownRepository.findAvailableAt(memberId)).contains(availableAt);
        Long ttl = redisTemplate.getExpire("member:zone-change-cooldown:" + memberId, TimeUnit.SECONDS);
        assertThat(ttl).isNotNull().isPositive().isLessThanOrEqualTo(Duration.ofDays(30).toSeconds());
    }

    @Test
    @DisplayName("이미 변경 제한 기록이 있는 회원에게 저장하면 false를 반환하고 기존 변경 가능 일시가 유지된다.")
    void saveIfAbsent_existingCooldown_returnsFalseAndKeepsExistingValue() {
        // given
        Long memberId = 1L;
        OffsetDateTime existingAvailableAt = OffsetDateTime.of(2027, 1, 11, 9, 0, 0, 0, ZoneOffset.ofHours(9));
        zoneChangeCooldownRepository.saveIfAbsent(memberId, existingAvailableAt, Duration.ofDays(30));

        // when
        boolean saved = zoneChangeCooldownRepository.saveIfAbsent(
                memberId, existingAvailableAt.plusDays(1), Duration.ofDays(30)
        );

        // then
        assertThat(saved).isFalse();
        assertThat(zoneChangeCooldownRepository.findAvailableAt(memberId)).contains(existingAvailableAt);
    }

    @Test
    @DisplayName("변경 제한 기록이 없는 회원의 변경 가능 일시를 조회하면 빈 Optional을 반환한다.")
    void findAvailableAt_noCooldown_returnsEmpty() {
        // given
        Long memberId = 1L;

        // when
        Optional<OffsetDateTime> result = zoneChangeCooldownRepository.findAvailableAt(memberId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("변경 제한 기록을 삭제하면 Redis에서 해당 회원의 키가 제거된다.")
    void deleteByMemberId_existingCooldown_removesKey() {
        // given
        Long memberId = 1L;
        OffsetDateTime availableAt = OffsetDateTime.of(2027, 1, 11, 9, 0, 0, 0, ZoneOffset.ofHours(9));
        zoneChangeCooldownRepository.saveIfAbsent(memberId, availableAt, Duration.ofDays(30));

        // when
        zoneChangeCooldownRepository.deleteByMemberId(memberId);

        // then
        assertThat(redisTemplate.hasKey("member:zone-change-cooldown:" + memberId)).isFalse();
    }
}
