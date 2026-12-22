package com.momentseoul.momentseoul.ai.infrastructure;

import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import java.time.Duration;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class PopularPlaceRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    public void save(Long zoneId, List<PopularPlace> places, Duration ttl) {
        redisTemplate.opsForValue().set(key(zoneId), objectMapper.writeValueAsString(places), ttl);
    }

    /**
     * 저장된 결과가 없으면 빈 Optional을, 자주 언급된 장소가 없다는 결과가 저장되어 있으면 빈 목록을 반환한다.
     */
    public Optional<List<PopularPlace>> findByZoneId(Long zoneId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(zoneId)))
                .map(value -> List.of(objectMapper.readValue(value, PopularPlace[].class)));
    }

    private String key(Long zoneId) {
        return "ai:popular-places:" + zoneId;
    }
}
