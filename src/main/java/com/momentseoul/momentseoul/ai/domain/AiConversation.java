package com.momentseoul.momentseoul.ai.domain;

import java.util.ArrayList;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

/**
 * 설이와 나눈 대화. 최근 3턴만 오래된 순서로 가진다.
 */
public record AiConversation(String conversationId, List<ConversationTurn> turns) {

    public AiConversation {
        turns = List.copyOf(turns);
    }

    public static AiConversation start() {
        return new AiConversation(UUID.randomUUID().toString(), List.of());
    }

    /**
     * 턴을 뒤에 추가한 새 대화를 반환한다. 3턴을 넘으면 오래된 턴부터 버린다.
     */
    public AiConversation append(ConversationTurn turn) {
        List<ConversationTurn> appended = new ArrayList<>(turns);
        appended.add(turn);
        int from = Math.max(0, appended.size() - 3);
        return new AiConversation(conversationId, appended.subList(from, appended.size()));
    }

    /**
     * 이 대화에서 이미 추천한 게시글 ID를 중복 없이 반환한다.
     */
    public Set<Long> recommendedPostIds() {
        return turns.stream()
                .flatMap(turn -> turn.postIds().stream())
                .collect(Collectors.toSet());
    }
}
