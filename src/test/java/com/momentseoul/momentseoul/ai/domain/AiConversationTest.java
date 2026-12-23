package com.momentseoul.momentseoul.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;

import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class AiConversationTest {

    @Test
    @DisplayName("3턴을 넘게 추가하면 대화 ID를 유지하고 최근 3턴만 오래된 순서로 남긴다.")
    void append_overThreeTurns_keepsLatestThree() {
        // given
        AiConversation conversation = AiConversation.start();

        // when
        AiConversation appended = conversation
                .append(turn("질문1", 1L))
                .append(turn("질문2", 2L))
                .append(turn("질문3", 3L))
                .append(turn("질문4", 4L));

        // then
        assertThat(appended.conversationId()).isEqualTo(conversation.conversationId());
        assertThat(appended.turns()).extracting(ConversationTurn::question)
                .containsExactly("질문2", "질문3", "질문4");
    }

    @Test
    @DisplayName("모든 턴에서 추천한 게시글 ID를 중복 없이 반환한다.")
    void recommendedPostIds_multipleTurns_returnsDistinctIds() {
        // given
        AiConversation conversation = AiConversation.start()
                .append(turn("질문1", 1L, 2L))
                .append(turn("질문2"))
                .append(turn("질문3", 2L, 3L));

        // when & then
        assertThat(conversation.recommendedPostIds()).containsExactlyInAnyOrder(1L, 2L, 3L);
    }

    private ConversationTurn turn(String question, Long... postIds) {
        return new ConversationTurn(question, "제목", "설명", List.of(postIds));
    }
}
