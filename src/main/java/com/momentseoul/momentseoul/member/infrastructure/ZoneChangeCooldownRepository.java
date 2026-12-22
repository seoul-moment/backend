package com.momentseoul.momentseoul.member.infrastructure;

import java.time.Duration;
import java.time.OffsetDateTime;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class ZoneChangeCooldownRepository {

    private final StringRedisTemplate redisTemplate;

    public boolean saveIfAbsent(Long memberId, OffsetDateTime availableAt, Duration ttl) {
        Boolean saved = redisTemplate.opsForValue().setIfAbsent(key(memberId), availableAt.toString(), ttl);
        return Boolean.TRUE.equals(saved);
    }

    public Optional<OffsetDateTime> findAvailableAt(Long memberId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(memberId)))
                .map(OffsetDateTime::parse);
    }

    public void deleteByMemberId(Long memberId) {
        redisTemplate.delete(key(memberId));
    }

    private String key(Long memberId) {
        return "member:zone-change-cooldown:" + memberId;
    }
}
