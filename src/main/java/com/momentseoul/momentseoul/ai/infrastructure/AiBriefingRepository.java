package com.momentseoul.momentseoul.ai.infrastructure;

import com.momentseoul.momentseoul.ai.domain.AiBriefing;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class AiBriefingRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public void save(Long zoneId, AiBriefing briefing, Duration ttl) {
        redisTemplate.opsForValue().set(key(zoneId), objectMapper.writeValueAsString(briefing), ttl);
    }

    public Optional<AiBriefing> findByZoneId(Long zoneId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(zoneId)))
                .map(value -> objectMapper.readValue(value, AiBriefing.class));
    }

    private String key(Long zoneId) {
        return "ai:briefing:" + zoneId;
    }
}
