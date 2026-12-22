package com.momentseoul.momentseoul.ai.domain;

import java.util.List;

/**
 * 지하철역. 환승역은 노선별 좌표를 모두 가진다.
 *
 * @param name '역'을 뺀 이름 (예: 강남)
 */
public record Station(String name, List<Coordinate> coordinates) {

    public Station {
        coordinates = List.copyOf(coordinates);
    }
}