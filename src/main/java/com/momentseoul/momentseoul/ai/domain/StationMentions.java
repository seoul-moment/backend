package com.momentseoul.momentseoul.ai.domain;

import java.util.List;

/**
 * 질문에서 찾은 역.
 *
 * @param stations   역 데이터에 있는 역
 * @param hasUnknown 역 데이터에 없는 역도 언급했는지 여부
 */
public record StationMentions(List<Station> stations, boolean hasUnknown) {

    public boolean isEmpty() {
        return stations.isEmpty() && !hasUnknown;
    }
}