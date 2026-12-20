package com.momentseoul.momentseoul.zone.mapper;

import com.momentseoul.momentseoul.support.RepositoryTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.context.jdbc.Sql;

import java.util.Locale;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@RepositoryTest
@RequiredArgsConstructor
@Sql(scripts = "/sql/zone-schema.sql", executionPhase = Sql.ExecutionPhase.BEFORE_TEST_CLASS)
class ZoneMapperTest {

    private final ZoneMapper zoneMapper;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("존재하는 zoneId로 조회하면 해당 Zone을 반환한다.")
    void findById_existingZone_returnsZone() {
        // given
        Long zoneId = insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneMapper.findById(zoneId);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().getZoneId()).isEqualTo(zoneId);
        assertThat(result.get().getZoneName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("존재하지 않는 zoneId로 조회하면 빈 결과를 반환한다.")
    void findById_nonExistingZone_returnsEmpty() {
        // given
        Long nonExistingZoneId = 999L;

        // when
        Optional<Zone> result = zoneMapper.findById(nonExistingZoneId);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("좌표가 Zone 경계 내부에 있으면 해당 Zone을 반환한다.")
    void findByCoordinate_pointInsideZone_returnsZone() {
        // given
        Long zoneId = insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(37.4979, 127.0276);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().getZoneId()).isEqualTo(zoneId);
        assertThat(result.get().getZoneName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("좌표가 어느 Zone 경계에도 속하지 않으면 빈 결과를 반환한다.")
    void findByCoordinate_pointOutsideAllZones_returnsEmpty() {
        // given
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(35.1796, 129.0756);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("좌표가 Zone 경계선 위에 있으면 빈 결과를 반환한다.")
    void findByCoordinate_pointOnBoundary_returnsEmpty() {
        // given
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(37.40, 127.05);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("좌표가 여러 Zone에 동시에 속하면 zone_id가 가장 작은 Zone을 반환한다.")
    void findByCoordinate_pointInOverlappingZones_returnsSmallestZoneId() {
        // given
        Long firstZoneId = insertZone("서초구", 126.95, 37.40, 127.05, 37.55);
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(37.4979, 127.0276);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().getZoneId()).isEqualTo(firstZoneId);
        assertThat(result.get().getZoneName()).isEqualTo("서초구");
    }

    private Long insertZone(String zoneName, double minLng, double minLat, double maxLng, double maxLat) {
        String wkt = String.format(
                Locale.ROOT,
                "MULTIPOLYGON(((%f %f, %f %f, %f %f, %f %f, %f %f)))",
                minLng, minLat, maxLng, minLat, maxLng, maxLat, minLng, maxLat, minLng, minLat
        );
        jdbcTemplate.update(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName, wkt
        );
        return jdbcTemplate.queryForObject(
                "SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName
        );
    }
}