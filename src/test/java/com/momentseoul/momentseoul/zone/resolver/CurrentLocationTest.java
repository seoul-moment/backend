package com.momentseoul.momentseoul.zone.resolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;

class CurrentLocationTest {

    @Test
    @DisplayName("좌표와 Zone이 모두 있으면 requireZone이 해당 Zone을 반환한다.")
    void requireZone_withCoordinatesAndZone_returnsZone() {
        // given
        Zone zone = mock(Zone.class);
        CurrentLocation location = new CurrentLocation(37.4981, 127.0285, zone);

        // when
        Zone result = location.requireZone();

        // then
        assertThat(location.hasCoordinates()).isTrue();
        assertThat(result).isSameAs(zone);
    }

    @Test
    @DisplayName("위치 헤더가 없는 empty 상태에서 requireZone을 호출하면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void requireZone_emptyLocation_throwsMissingLocationHeader() {
        // given
        CurrentLocation location = CurrentLocation.empty();

        // when & then
        assertThat(location.hasCoordinates()).isFalse();
        assertThatThrownBy(location::requireZone)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("좌표는 있지만 서울 외 지역(zone이 null)이면 requireZone 호출 시 OUT_OF_SERVICE_AREA 예외가 발생한다.")
    void requireZone_coordinatesWithoutZone_throwsOutOfServiceArea() {
        // given
        CurrentLocation location = new CurrentLocation(35.1796, 129.0756, null);

        // when & then
        assertThat(location.hasCoordinates()).isTrue();
        assertThatThrownBy(location::requireZone)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.OUT_OF_SERVICE_AREA);
    }
}
