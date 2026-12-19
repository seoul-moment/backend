package com.momentseoul.momentseoul.zone.resolver;

import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.response.ApiResponse;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.util.LinkedHashMap;
import java.util.Map;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.context.annotation.Import;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RestController;

@ApiTest
@Import(CurrentZoneArgumentResolverIntegrationTest.TestZoneController.class)
@RequiredArgsConstructor
class CurrentZoneArgumentResolverIntegrationTest {

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final DataSource dataSource;

    @BeforeEach
    void setUp() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ClassPathResource("sql/zone-data.sql")
        );
        populator.execute(dataSource);
    }

    @Test
    @DisplayName("유효한 서울시 좌표 헤더로 요청하면 판정된 Zone이 컨트롤러 파라미터로 주입된다.")
    void requiredZone_validSeoulCoordinate_injectsZone() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/required")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.4981")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.zoneId").isNumber())
                .andExpect(jsonPath("$.data.zoneName").value("강남구"));
    }

    @Test
    @DisplayName("위치 헤더가 누락되면 400 상태와 Z_001 에러 코드로 응답한다.")
    void requiredZone_missingLocationHeader_returns400() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/required")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()))
                .andExpect(jsonPath("$.error.message").value(ZoneError.MISSING_LOCATION_HEADER.getMessage()));
    }

    @Test
    @DisplayName("위도 또는 경도가 허용 범위를 벗어나면 400 상태와 Z_002 에러 코드로 응답한다.")
    void requiredZone_outOfRangeCoordinate_returns400() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/required")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "95.0")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.INVALID_COORDINATE.getCode()))
                .andExpect(jsonPath("$.error.message").value(ZoneError.INVALID_COORDINATE.getMessage()));
    }

    @Test
    @DisplayName("위치 헤더가 숫자가 아니면 400 상태와 Z_002 에러 코드로 응답한다.")
    void requiredZone_nonNumericHeader_returns400() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/required")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "abc")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.INVALID_COORDINATE.getCode()));
    }

    @Test
    @DisplayName("서울 외 지역 좌표로 요청하면 403 상태와 Z_003 에러 코드로 응답한다.")
    void requiredZone_outsideSeoul_returns403() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/required")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.3947")
                        .header("X-Longitude", "127.1112"))
                .andExpect(status().isForbidden())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.OUT_OF_SERVICE_AREA.getCode()))
                .andExpect(jsonPath("$.error.message").value(ZoneError.OUT_OF_SERVICE_AREA.getMessage()));
    }

    @Test
    @DisplayName("required=false 파라미터에 서울 외 지역 좌표로 요청하면 200 OK와 null Zone이 주입된다.")
    void optionalZone_outsideSeoul_injectsNull() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/optional")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.3947")
                        .header("X-Longitude", "127.1112"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(false))
                .andExpect(jsonPath("$.data.zoneName").doesNotExist());
    }

    @Test
    @DisplayName("CurrentLocation 파라미터에 유효한 서울시 좌표 헤더로 요청하면 좌표와 Zone이 함께 주입된다.")
    void requiredLocation_validSeoulCoordinate_injectsLocationWithZoneAndCoordinates() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/location")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.4981")
                        .header("X-Longitude", "127.0285"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.latitude").value(37.4981))
                .andExpect(jsonPath("$.data.longitude").value(127.0285))
                .andExpect(jsonPath("$.data.zoneName").value("강남구"));
    }

    @Test
    @DisplayName("headerRequired=false 파라미터에 위치 헤더 없이 요청하면 200 OK와 빈 CurrentLocation이 주입된다.")
    void optionalHeaderLocation_withoutHeaders_injectsEmptyLocation() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/optional-header")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.hasCoordinates").value(false))
                .andExpect(jsonPath("$.data.zoneName").doesNotExist());
    }

    @Test
    @DisplayName("headerRequired=false 파라미터에 위치 헤더 중 하나만 전달하면 400 상태와 Z_001 에러를 반환한다.")
    void optionalHeaderLocation_onlyLatitudeHeader_returns400() throws Exception {
        // given
        String accessToken = jwtTokenProvider.issueAccessToken(1L);

        // when & then
        mockMvc.perform(get("/api/v1/test/zones/optional-header")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", "37.4981"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @RestController
    static class TestZoneController {

        @GetMapping("/api/v1/test/zones/required")
        ApiResponse<Map<String, Object>> requiredZone(@CurrentZone Zone zone) {
            return ApiResponse.success(Map.of(
                    "zoneId", zone.getZoneId(),
                    "zoneName", zone.getZoneName()
            ));
        }

        @GetMapping("/api/v1/test/zones/optional")
        ApiResponse<Map<String, Object>> optionalZone(@CurrentZone(required = false) Zone zone) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("inServiceArea", zone != null);
            body.put("zoneName", zone != null ? zone.getZoneName() : null);
            return ApiResponse.success(body);
        }

        @GetMapping("/api/v1/test/zones/location")
        ApiResponse<Map<String, Object>> requiredLocation(@CurrentZone CurrentLocation location) {
            return ApiResponse.success(Map.of(
                    "latitude", location.latitude(),
                    "longitude", location.longitude(),
                    "zoneName", location.zone().getZoneName()
            ));
        }

        @GetMapping("/api/v1/test/zones/optional-header")
        ApiResponse<Map<String, Object>> optionalHeaderLocation(
                @CurrentZone(required = false, headerRequired = false) CurrentLocation location
        ) {
            Map<String, Object> body = new LinkedHashMap<>();
            body.put("hasCoordinates", location.hasCoordinates());
            body.put("zoneName", location.zone() != null ? location.zone().getZoneName() : null);
            return ApiResponse.success(body);
        }
    }
}
