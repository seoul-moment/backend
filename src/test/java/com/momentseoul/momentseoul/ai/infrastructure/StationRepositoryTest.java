package com.momentseoul.momentseoul.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.Coordinate;
import com.momentseoul.momentseoul.ai.domain.Station;
import java.util.Optional;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class StationRepositoryTest {

    private final StationRepository stationRepository = new StationRepository();

    @Test
    @DisplayName("환승역을 조회하면 노선별 좌표를 모두 반환한다.")
    void findByName_transferStation_returnsAllLineCoordinates() {
        // given
        String name = "강남";

        // when
        Optional<Station> station = stationRepository.findByName(name);

        // then
        assertThat(station).hasValueSatisfying(found -> assertThat(found.coordinates()).containsExactlyInAnyOrder(
                new Coordinate(37.49799, 127.027912),
                new Coordinate(37.496837, 127.028104)
        ));
    }

    @Test
    @DisplayName("역 데이터에 없는 이름을 조회하면 빈 Optional을 반환한다.")
    void findByName_unknownStation_returnsEmpty() {
        // given
        String name = "없는이름";

        // when
        Optional<Station> station = stationRepository.findByName(name);

        // then
        assertThat(station).isEmpty();
    }

    @Test
    @DisplayName("역 이름은 '역'과 괄호·구분 기호를 뺀 한글·영문·숫자로만 이루어진다.")
    void findAllNames_containsOnlyNormalizedNames() {
        // given & when & then
        assertThat(stationRepository.findAllNames())
                .isNotEmpty()
                .allMatch(name -> name.matches("[가-힣A-Za-z0-9]{2,}"))
                .noneMatch(name -> name.endsWith("역"));
    }
}