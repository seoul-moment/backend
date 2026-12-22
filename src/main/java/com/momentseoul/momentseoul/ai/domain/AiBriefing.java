package com.momentseoul.momentseoul.ai.domain;

import java.time.LocalDateTime;

/**
 * Zone의 최근 게시글을 한 문장으로 요약한 브리핑.
 */
public record AiBriefing(String summary, LocalDateTime generatedAt) {
}
