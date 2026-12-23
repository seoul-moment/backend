package com.momentseoul.momentseoul.ai.infrastructure;

import com.momentseoul.momentseoul.ai.domain.AiConversation;
import java.time.Duration;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;
import tools.jackson.databind.ObjectMapper;

@Component
@RequiredArgsConstructor
public class AiConversationRepository {

    private final StringRedisTemplate redisTemplate;
    private final ObjectMapper objectMapper;

    /**
     * 저장할 때마다 TTL을 다시 설정하므로 마지막 질문을 기준으로 만료된다.
     */
    public void save(Long memberId, Long zoneId, AiConversation conversation, Duration ttl) {
        redisTemplate.opsForValue().set(
                key(memberId, zoneId, conversation.conversationId()),
                objectMapper.writeValueAsString(conversation),
                ttl
        );
    }

    /**
     * 만료됐거나 다른 회원·다른 Zone의 대화이면 빈 Optional을 반환한다.
     */
    public Optional<AiConversation> find(Long memberId, Long zoneId, String conversationId) {
        return Optional.ofNullable(redisTemplate.opsForValue().get(key(memberId, zoneId, conversationId)))
                .map(value -> objectMapper.readValue(value, AiConversation.class));
    }

    private String key(Long memberId, Long zoneId, String conversationId) {
        return "ai:conversation:" + memberId + ":" + zoneId + ":" + conversationId;
    }
}
