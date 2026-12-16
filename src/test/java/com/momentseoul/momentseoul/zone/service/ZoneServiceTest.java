package com.momentseoul.momentseoul.zone.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.util.Locale;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

@ServiceTest
@RequiredArgsConstructor
class ZoneServiceTest {

    private final ZoneService zoneService;
    private final JdbcTemplate jdbcTemplate;

    @Test
    @DisplayName("좌표가 Zone 경계 내부에 있으면 verifyZone이 해당 Zone을 반환한다.")
    void verifyZone_insideZone_returnsZone() {
        // given
        Long zoneId = insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Zone zone = zoneService.verifyZone(37.4979, 127.0276);

        // then
        assertThat(zone.getZoneId()).isEqualTo(zoneId);
        assertThat(zone.getZoneName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("좌표가 어느 Zone에도 속하지 않으면 verifyZone이 OUT_OF_SERVICE_AREA 예외를 던진다.")
    void verifyZone_outsideAllZones_throwsOutOfServiceArea() {
        // given
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(35.1796, 129.0756))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.OUT_OF_SERVICE_AREA);
    }

    @Test
    @DisplayName("좌표가 Zone 경계선 위에 있으면 verifyZone이 OUT_OF_SERVICE_AREA 예외를 던진다.")
    void verifyZone_onZoneBoundary_throwsOutOfServiceArea() {
        // given
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(37.40, 127.05))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.OUT_OF_SERVICE_AREA);
    }

    @Test
    @DisplayName("좌표가 여러 Zone에 동시에 속하면 verifyZone이 zone_id가 가장 작은 Zone을 반환한다.")
    void verifyZone_overlappingZones_returnsSmallestZoneId() {
        // given
        Long firstZoneId = insertZone("서초구", 126.95, 37.40, 127.05, 37.55);
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Zone zone = zoneService.verifyZone(37.4979, 127.0276);

        // then
        assertThat(zone.getZoneId()).isEqualTo(firstZoneId);
        assertThat(zone.getZoneName()).isEqualTo("서초구");
    }

    @Test
    @DisplayName("좌표가 어느 Zone에도 속하지 않으면 findZone이 빈 Optional을 반환한다.")
    void findZone_outsideAllZones_returnsEmpty() {
        // given
        insertZone("강남구", 127.00, 37.40, 127.10, 37.55);

        // when
        Optional<Zone> result = zoneService.findZone(35.1796, 129.0756);

        // then
        assertThat(result).isEmpty();
    }

    @Test
    @DisplayName("위도가 -90 미만이면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_latitudeBelowMin_throwsInvalidCoordinate() {
        // given
        double latitude = -90.0001;
        double longitude = 127.0276;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("위도가 90을 초과하면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_latitudeAboveMax_throwsInvalidCoordinate() {
        // given
        double latitude = 90.0001;
        double longitude = 127.0276;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("경도가 -180 미만이면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_longitudeBelowMin_throwsInvalidCoordinate() {
        // given
        double latitude = 37.4979;
        double longitude = -180.0001;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("경도가 180을 초과하면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_longitudeAboveMax_throwsInvalidCoordinate() {
        // given
        double latitude = 37.4979;
        double longitude = 180.0001;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("위도가 NaN이면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_latitudeNaN_throwsInvalidCoordinate() {
        // given
        double latitude = Double.NaN;
        double longitude = 127.0276;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("경도가 무한대이면 INVALID_COORDINATE 예외가 발생한다.")
    void verifyZone_longitudeInfinity_throwsInvalidCoordinate() {
        // given
        double latitude = 37.4979;
        double longitude = Double.POSITIVE_INFINITY;

        // when & then
        assertThatThrownBy(() -> zoneService.verifyZone(latitude, longitude))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("위도(-90~90)와 경도(-180~180) 경계값 좌표는 범위 검증을 통과한다.")
    void findZone_boundaryCoordinates_passesRangeValidation() {
        // given
        double minLatitude = -90.0;
        double maxLongitude = 180.0;

        // when
        Optional<Zone> result = zoneService.findZone(minLatitude, maxLongitude);

        // then
        assertThat(result).isEmpty();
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
