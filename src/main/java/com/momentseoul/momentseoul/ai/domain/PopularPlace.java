package com.momentseoul.momentseoul.ai.domain;

/**
 * 최근 게시글에서 자주 언급된 장소.
 *
 * @param name 게시글 본문에 적힌 장소 이름
 * @param postCount 장소를 언급한 게시글 수
 */
public record PopularPlace(String name, int postCount) {
}
