package com.momentseoul.momentseoul.ai.service;

import java.util.List;

/**
 * LLM이 찾은 장소 이름. 검증 전 값이므로 게시글 본문에 있는지 확인한 뒤 사용한다.
 */
public record ExtractedPlaces(List<String> names) {
}
