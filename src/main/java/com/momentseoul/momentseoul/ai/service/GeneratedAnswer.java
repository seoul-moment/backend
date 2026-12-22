package com.momentseoul.momentseoul.ai.service;

import java.util.List;

/**
 * LLM이 만든 답변. postIds는 검증 전 값이므로 조회한 게시글인지 확인한 뒤 사용한다.
 */
public record GeneratedAnswer(String title, String description, List<Long> postIds) {
}