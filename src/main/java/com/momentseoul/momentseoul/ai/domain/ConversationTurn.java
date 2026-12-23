package com.momentseoul.momentseoul.ai.domain;

import java.util.List;

/**
 * 대화 한 턴. 회원의 질문과 그 질문에 실제로 응답한 내용을 가진다.
 *
 * @param postIds 근거로 보여 준 게시글 ID (안내 문구처럼 근거가 없으면 빈 목록)
 */
public record ConversationTurn(String question, String title, String description, List<Long> postIds) {

    public ConversationTurn {
        postIds = List.copyOf(postIds);
    }
}
