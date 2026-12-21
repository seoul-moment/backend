package com.momentseoul.momentseoul.zone.controller;

import static org.hamcrest.Matchers.nullValue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;
import org.springframework.test.web.servlet.MockMvc;

@ApiTest
@RequiredArgsConstructor
class LocationControllerTest {

    // 강남구 / 마포구 내부 좌표, 서울 밖(성남시 분당구) 좌표 (zone-data.sql 실제 경계 기준)
    private static final String GANGNAM_LAT = "37.4981";
    private static final String GANGNAM_LNG = "127.0285";
    private static final String OUTSIDE_SEOUL_LAT = "37.3947";
    private static final String OUTSIDE_SEOUL_LNG = "127.1112";

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    private Long gangnamZoneId;
    private Long mapoZoneId;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnamZoneId = findZoneId("강남구");
        mapoZoneId = findZoneId("마포구");
    }

    // ===================== GET /api/v1/locations/current =====================

    @Test
    @DisplayName("인증 토큰 없이 서울 내 좌표로 조회하면 200 OK와 Zone 정보, null residentType을 반환한다.")
    void getCurrentLocation_anonymousInSeoul_returnsZoneWithoutResidentType() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.zoneId").value(gangnamZoneId))
                .andExpect(jsonPath("$.data.zoneName").value("강남구"))
                .andExpect(jsonPath("$.data.residentType").value(nullValue()));
    }

    @Test
    @DisplayName("등록 동네가 현재 Zone과 같은 회원이 조회하면 200 OK와 residentType RESIDENT를 반환한다.")
    void getCurrentLocation_residentMember_returnsResident() throws Exception {
        // given
        Long memberId = insertMember("resident1", gangnamZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.zoneId").value(gangnamZoneId))
                .andExpect(jsonPath("$.data.zoneName").value("강남구"))
                .andExpect(jsonPath("$.data.residentType").value("RESIDENT"));
    }

    @Test
    @DisplayName("등록 동네가 현재 Zone과 다른 회원이 조회하면 200 OK와 residentType VISITOR를 반환한다.")
    void getCurrentLocation_memberFromOtherZone_returnsVisitor() throws Exception {
        // given
        Long memberId = insertMember("visitor1", mapoZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.residentType").value("VISITOR"));
    }

    @Test
    @DisplayName("등록 동네가 없는(서울 비거주) 회원이 서울 내 좌표로 조회하면 200 OK와 residentType VISITOR를 반환한다.")
    void getCurrentLocation_memberWithoutRegisteredZone_returnsVisitor() throws Exception {
        // given
        Long memberId = insertMember("nonresident", null, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(true))
                .andExpect(jsonPath("$.data.residentType").value("VISITOR"));
    }

    @Test
    @DisplayName("인증 토큰 없이 서울 밖 좌표로 조회하면 에러가 아닌 200 OK와 inServiceArea false, null Zone 정보를 반환한다.")
    void getCurrentLocation_anonymousOutsideSeoul_returnsOutOfServiceArea() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header("X-Latitude", OUTSIDE_SEOUL_LAT)
                        .header("X-Longitude", OUTSIDE_SEOUL_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(false))
                .andExpect(jsonPath("$.data.zoneId").value(nullValue()))
                .andExpect(jsonPath("$.data.zoneName").value(nullValue()))
                .andExpect(jsonPath("$.data.residentType").value(nullValue()));
    }

    @Test
    @DisplayName("로그인 회원이 서울 밖 좌표로 조회하면 200 OK와 inServiceArea false, null residentType을 반환한다.")
    void getCurrentLocation_memberOutsideSeoul_returnsNullResidentType() throws Exception {
        // given
        Long memberId = insertMember("resident1", gangnamZoneId, "ACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", OUTSIDE_SEOUL_LAT)
                        .header("X-Longitude", OUTSIDE_SEOUL_LNG))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.inServiceArea").value(false))
                .andExpect(jsonPath("$.data.residentType").value(nullValue()));
    }

    @Test
    @DisplayName("탈퇴한 회원의 토큰으로 서울 내 좌표를 조회하면 400 상태와 M_009 에러를 반환한다.")
    void getCurrentLocation_inactiveMember_returns400() throws Exception {
        // given
        Long memberId = insertMember("withdrawn", gangnamZoneId, "INACTIVE");
        String accessToken = jwtTokenProvider.issueAccessToken(memberId);

        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(MemberError.INACTIVE_MEMBER.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getCurrentLocation_missingLocationHeader_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/locations/current"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("범위를 벗어난 좌표로 조회하면 400 상태와 Z_002 에러를 반환한다.")
    void getCurrentLocation_invalidCoordinate_returns400() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header("X-Latitude", "91.0")
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(ZoneError.INVALID_COORDINATE.getCode()));
    }

    @Test
    @DisplayName("유효하지 않은 Access Token으로 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getCurrentLocation_invalidAccessToken_returns401() throws Exception {
        // when & then
        mockMvc.perform(get("/api/v1/locations/current")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer invalid-token")
                        .header("X-Latitude", GANGNAM_LAT)
                        .header("X-Longitude", GANGNAM_LNG))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.result").value("ERROR"))
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    // ===================== 테스트 헬퍼 =====================

    private Long findZoneId(String zoneName) {
        return jdbcTemplate.queryForObject("SELECT zone_id FROM zone WHERE zone_name = ?", Long.class, zoneName);
    }

    private Long insertMember(String nickname, Long zoneId, String status) {
        LocalDateTime now = LocalDateTime.now();
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", zoneId, status, now, now
        );
    }

    private Long insertAndReturnKey(String sql, Object... params) {
        KeyHolder keyHolder = new GeneratedKeyHolder();
        jdbcTemplate.update(connection -> {
            PreparedStatement ps = connection.prepareStatement(sql, Statement.RETURN_GENERATED_KEYS);
            for (int i = 0; i < params.length; i++) {
                ps.setObject(i + 1, params[i]);
            }
            return ps;
        }, keyHolder);
        return keyHolder.getKey().longValue();
    }
}
