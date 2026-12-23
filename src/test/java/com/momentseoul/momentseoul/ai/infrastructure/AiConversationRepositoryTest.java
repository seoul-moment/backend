package com.momentseoul.momentseoul.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.AiConversation;
import com.momentseoul.momentseoul.ai.domain.ConversationTurn;
import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class AiConversationRepositoryTest {

    private static final Duration TTL = Duration.ofMinutes(30);
    private static final AiConversation CONVERSATION = new AiConversation("conversation-1", List.of(
            new ConversationTurn("엄마랑 갈 만한 곳 추천해줘", "제목", "설명", List.of(1L, 2L))));

    private final AiConversationRepository aiConversationRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("대화를 저장하면 같은 내용으로 다시 조회할 수 있고 TTL이 설정된다.")
    void save_conversation_isStoredWithTtl() {
        // given & when
        aiConversationRepository.save(1L, 10L, CONVERSATION, TTL);

        // then
        assertThat(aiConversationRepository.find(1L, 10L, "conversation-1")).contains(CONVERSATION);
        assertThat(redisTemplate.getExpire("ai:conversation:1:10:conversation-1", TimeUnit.SECONDS))
                .isPositive()
                .isLessThanOrEqualTo(TTL.toSeconds());
    }

    @ParameterizedTest
    @CsvSource({"2, 10, conversation-1", "1, 11, conversation-1", "1, 10, conversation-2"})
    @DisplayName("회원·Zone·대화 ID 중 하나라도 다르면 빈 값을 반환한다.")
    void find_otherOwnerOrZoneOrId_returnsEmpty(Long memberId, Long zoneId, String conversationId) {
        // given
        aiConversationRepository.save(1L, 10L, CONVERSATION, TTL);

        // when & then
        assertThat(aiConversationRepository.find(memberId, zoneId, conversationId)).isEmpty();
    }
}
