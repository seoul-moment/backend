package com.momentseoul.momentseoul.zone.resolver;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.lang.reflect.Method;
import java.util.Optional;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.MethodParameter;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.web.context.request.ServletWebRequest;

class CurrentZoneArgumentResolverTest {

    private ZoneService zoneService;
    private CurrentZoneArgumentResolver resolver;

    @BeforeEach
    void setUp() {
        zoneService = mock(ZoneService.class);
        resolver = new CurrentZoneArgumentResolver(zoneService);
    }

    @Test
    @DisplayName("@CurrentZone이 붙은 Zone 타입 파라미터는 지원한다.")
    void supportsParameter_annotatedZone_returnsTrue() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);

        // when
        boolean supported = resolver.supportsParameter(parameter);

        // then
        assertThat(supported).isTrue();
    }

    @Test
    @DisplayName("@CurrentZone이 붙은 CurrentLocation 타입 파라미터는 지원한다.")
    void supportsParameter_annotatedCurrentLocation_returnsTrue() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredLocation", CurrentLocation.class);

        // when
        boolean supported = resolver.supportsParameter(parameter);

        // then
        assertThat(supported).isTrue();
    }

    @Test
    @DisplayName("@CurrentZone 어노테이션이 없는 Zone 파라미터는 지원하지 않는다.")
    void supportsParameter_unannotatedZone_returnsFalse() throws Exception {
        // given
        MethodParameter parameter = methodParameter("unannotatedZone", Zone.class);

        // when
        boolean supported = resolver.supportsParameter(parameter);

        // then
        assertThat(supported).isFalse();
    }

    @Test
    @DisplayName("@CurrentZone이 붙었더라도 Zone 타입이 아니면 지원하지 않는다.")
    void supportsParameter_annotatedNonZone_returnsFalse() throws Exception {
        // given
        MethodParameter parameter = methodParameter("annotatedString", String.class);

        // when
        boolean supported = resolver.supportsParameter(parameter);

        // then
        assertThat(supported).isFalse();
    }

    @Test
    @DisplayName("유효한 위치 헤더가 전달되면 verifyZone 결과 Zone을 반환한다.")
    void resolveArgument_validHeaders_returnsVerifiedZone() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);
        Zone expectedZone = mock(Zone.class);
        when(zoneService.verifyZone(37.4979, 127.0276)).thenReturn(expectedZone);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "37.4979");
        request.addHeader("X-Longitude", "127.0276");

        // when
        Object result = resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result).isSameAs(expectedZone);
        verify(zoneService).verifyZone(37.4979, 127.0276);
    }

    @Test
    @DisplayName("X-Latitude 헤더가 누락되면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void resolveArgument_missingLatitudeHeader_throwsMissingLocationHeader() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Longitude", "127.0276");

        // when & then
        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("X-Longitude 헤더가 누락되면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void resolveArgument_missingLongitudeHeader_throwsMissingLocationHeader() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "37.4979");

        // when & then
        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("위치 헤더 값이 공백이면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void resolveArgument_blankHeader_throwsMissingLocationHeader() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "   ");
        request.addHeader("X-Longitude", "127.0276");

        // when & then
        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("위치 헤더 값이 숫자가 아니면 INVALID_COORDINATE 예외가 발생한다.")
    void resolveArgument_nonNumericHeader_throwsInvalidCoordinate() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredZone", Zone.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "not-a-number");
        request.addHeader("X-Longitude", "127.0276");

        // when & then
        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.INVALID_COORDINATE);
    }

    @Test
    @DisplayName("required=false이고 서울 외 지역 좌표이면 null을 반환한다.")
    void resolveArgument_optionalOutsideSeoul_returnsNull() throws Exception {
        // given
        MethodParameter parameter = methodParameter("optionalZone", Zone.class);
        when(zoneService.findZone(35.1796, 129.0756)).thenReturn(Optional.empty());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "35.1796");
        request.addHeader("X-Longitude", "129.0756");

        // when
        Object result = resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result).isNull();
        verify(zoneService).findZone(35.1796, 129.0756);
    }

    @Test
    @DisplayName("required=false이고 서울 내 지역 좌표이면 해당 Zone을 반환한다.")
    void resolveArgument_optionalInsideSeoul_returnsZone() throws Exception {
        // given
        MethodParameter parameter = methodParameter("optionalZone", Zone.class);
        Zone expectedZone = mock(Zone.class);
        when(zoneService.findZone(37.4979, 127.0276)).thenReturn(Optional.of(expectedZone));

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "37.4979");
        request.addHeader("X-Longitude", "127.0276");

        // when
        Object result = resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result).isSameAs(expectedZone);
        verify(zoneService).findZone(37.4979, 127.0276);
    }

    @Test
    @DisplayName("CurrentLocation 파라미터에 유효한 위치 헤더가 전달되면 좌표와 Zone을 함께 반환한다.")
    void resolveArgument_requiredLocation_returnsCurrentLocationWithCoordinatesAndZone() throws Exception {
        // given
        MethodParameter parameter = methodParameter("requiredLocation", CurrentLocation.class);
        Zone expectedZone = mock(Zone.class);
        when(zoneService.verifyZone(37.4979, 127.0276)).thenReturn(expectedZone);

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "37.4979");
        request.addHeader("X-Longitude", "127.0276");

        // when
        CurrentLocation result = (CurrentLocation) resolver.resolveArgument(
                parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result.latitude()).isEqualTo(37.4979);
        assertThat(result.longitude()).isEqualTo(127.0276);
        assertThat(result.zone()).isSameAs(expectedZone);
    }

    @Test
    @DisplayName("headerRequired=false이고 두 위치 헤더가 모두 누락되면 CurrentLocation.empty()를 반환한다.")
    void resolveArgument_optionalHeaderMissingBothHeaders_returnsEmptyCurrentLocation() throws Exception {
        // given
        MethodParameter parameter = methodParameter("optionalHeaderLocation", CurrentLocation.class);
        MockHttpServletRequest request = new MockHttpServletRequest();

        // when
        CurrentLocation result = (CurrentLocation) resolver.resolveArgument(
                parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result).isEqualTo(CurrentLocation.empty());
        assertThat(result.hasCoordinates()).isFalse();
    }

    @Test
    @DisplayName("headerRequired=false여도 위치 헤더 중 하나만 전달되면 MISSING_LOCATION_HEADER 예외가 발생한다.")
    void resolveArgument_optionalHeaderMissingOneHeader_throwsMissingLocationHeader() throws Exception {
        // given
        MethodParameter parameter = methodParameter("optionalHeaderLocation", CurrentLocation.class);
        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "37.4979");

        // when & then
        assertThatThrownBy(() -> resolver.resolveArgument(parameter, null, new ServletWebRequest(request), null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(ZoneError.MISSING_LOCATION_HEADER);
    }

    @Test
    @DisplayName("headerRequired=false, required=false이고 서울 외 지역 좌표이면 좌표만 채워진 CurrentLocation을 반환한다.")
    void resolveArgument_optionalHeaderOutsideSeoul_returnsLocationWithNullZone() throws Exception {
        // given
        MethodParameter parameter = methodParameter("optionalHeaderLocation", CurrentLocation.class);
        when(zoneService.findZone(35.1796, 129.0756)).thenReturn(Optional.empty());

        MockHttpServletRequest request = new MockHttpServletRequest();
        request.addHeader("X-Latitude", "35.1796");
        request.addHeader("X-Longitude", "129.0756");

        // when
        CurrentLocation result = (CurrentLocation) resolver.resolveArgument(
                parameter, null, new ServletWebRequest(request), null);

        // then
        assertThat(result.latitude()).isEqualTo(35.1796);
        assertThat(result.longitude()).isEqualTo(129.0756);
        assertThat(result.zone()).isNull();
    }

    private MethodParameter methodParameter(String methodName, Class<?> paramType) throws Exception {
        Method method = SampleController.class.getDeclaredMethod(methodName, paramType);
        return new MethodParameter(method, 0);
    }

    @SuppressWarnings("unused")
    private static class SampleController {

        void requiredZone(@CurrentZone Zone zone) {
        }

        void requiredLocation(@CurrentZone CurrentLocation location) {
        }

        void optionalZone(@CurrentZone(required = false) Zone zone) {
        }

        void optionalHeaderLocation(@CurrentZone(required = false, headerRequired = false) CurrentLocation location) {
        }

        void unannotatedZone(Zone zone) {
        }

        void annotatedString(@CurrentZone String value) {
        }
    }
}
