package com.momentseoul.momentseoul.ai.service;

import com.momentseoul.momentseoul.ai.domain.AnswerIntent;
import java.util.List;

/**
 * LLM이 만든 답변. postIds는 검증 전 값이므로 조회한 게시글인지 확인한 뒤 사용한다.
 */
public record GeneratedAnswer(AnswerIntent intent, String title, String description, List<Long> postIds) {
}
