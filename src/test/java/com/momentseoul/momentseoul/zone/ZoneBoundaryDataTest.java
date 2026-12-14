package com.momentseoul.momentseoul.zone;

import com.momentseoul.momentseoul.support.RepositoryTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.mapper.ZoneMapper;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;

import javax.sql.DataSource;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.assertj.core.api.Assertions.assertThat;

@RepositoryTest
@RequiredArgsConstructor
class ZoneBoundaryDataTest {

    private final DataSource dataSource;
    private final JdbcTemplate jdbcTemplate;
    private final ZoneMapper zoneMapper;

    @BeforeEach
    void setUp() {
        executeZoneDataScript();
    }

    @Test
    @DisplayName("Zone 경계 데이터 적재 스크립트를 실행하면 서울시 25개 자치구가 모두 저장된다.")
    void loadZoneData_insertsAll25SeoulDistricts() {
        // given
        List<String> expectedDistricts = List.of(
                "강남구", "강동구", "강북구", "강서구", "관악구",
                "광진구", "구로구", "금천구", "노원구", "도봉구",
                "동대문구", "동작구", "마포구", "서대문구", "서초구",
                "성동구", "성북구", "송파구", "양천구", "영등포구",
                "용산구", "은평구", "종로구", "중구", "중랑구"
        );

        // when
        List<String> zoneNames = jdbcTemplate.queryForList(
                "SELECT zone_name FROM zone ORDER BY zone_name",
                String.class
        );

        // then
        assertThat(zoneNames).containsExactlyElementsOf(expectedDistricts);
    }

    @Test
    @DisplayName("적재된 모든 Zone 경계는 유효한 SRID 4326 MULTIPOLYGON이며 정상적인 자치구 면적을 가진다.")
    void loadZoneData_allBoundariesAreValidSrid4326MultiPolygons() {
        // given
        String query = """
                SELECT zone_name,
                       ST_IsValid(boundary) AS is_valid,
                       ST_SRID(boundary) AS srid,
                       ST_GeometryType(boundary) AS geom_type,
                       ST_Area(boundary) AS area_sqm
                FROM zone
                """;

        // when
        List<Map<String, Object>> rows = jdbcTemplate.queryForList(query);

        // then
        assertThat(rows).hasSize(25);
        assertThat(rows).allSatisfy(row -> {
            assertThat(((Number) row.get("is_valid")).intValue()).isEqualTo(1);
            assertThat(((Number) row.get("srid")).intValue()).isEqualTo(4326);
            assertThat(row.get("geom_type")).isEqualTo("MULTIPOLYGON");
            double areaSqm = ((Number) row.get("area_sqm")).doubleValue();
            assertThat(areaSqm).isBetween(5_000_000.0, 60_000_000.0);
        });
    }

    @Test
    @DisplayName("Zone 경계 데이터 적재 스크립트를 중복 실행해도 25개 자치구 데이터가 멱등하게 유지된다.")
    void loadZoneData_reExecution_isIdempotent() {
        // given
        Integer initialCount = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM zone", Integer.class);
        assertThat(initialCount).isEqualTo(25);

        // when
        executeZoneDataScript();

        // then
        Integer countAfterReExecution = jdbcTemplate.queryForObject("SELECT COUNT(*) FROM zone", Integer.class);
        assertThat(countAfterReExecution).isEqualTo(25);
    }

    @Test
    @DisplayName("적재된 서울시 25개 자치구 경계 간에는 서로 겹치는 영역이 존재하지 않는다.")
    void loadZoneData_noOverlappingZones() {
        // given
        String overlapQuery = """
                SELECT z1.zone_name AS zone1,
                       z2.zone_name AS zone2
                FROM zone z1
                JOIN zone z2 ON z1.zone_id < z2.zone_id
                WHERE ST_Overlaps(z1.boundary, z2.boundary)
                   OR ST_Contains(z1.boundary, z2.boundary)
                   OR ST_Within(z1.boundary, z2.boundary)
                """;

        // when
        List<Map<String, Object>> overlaps = jdbcTemplate.queryForList(overlapQuery);

        // then
        assertThat(overlaps).isEmpty();
    }

    @Test
    @DisplayName("좌표 기반 Zone 판정 쿼리에서 boundary 공간 인덱스가 정상적으로 활용된다.")
    void findByCoordinate_usesSpatialIndex() {
        // given
        jdbcTemplate.execute("ANALYZE TABLE zone");

        // when
        List<Map<String, Object>> plan = jdbcTemplate.queryForList("""
                EXPLAIN FORMAT=TRADITIONAL
                SELECT zone_id, zone_name
                FROM zone
                WHERE ST_Contains(
                    boundary,
                    ST_GeomFromText('POINT(127.0285 37.4981)', 4326, 'axis-order=long-lat')
                )
                ORDER BY zone_id
                LIMIT 1
                """);

        // then
        assertThat(plan).hasSize(1);
        Map<String, Object> row = plan.getFirst();
        assertThat(String.valueOf(row.get("possible_keys"))).contains("idx_zone_boundary");
        assertThat(row.get("key")).isEqualTo("idx_zone_boundary");
        assertThat(row.get("type")).isEqualTo("range");
    }

    @Test
    @DisplayName("강남역 좌표로 위치를 판정하면 강남구가 매칭된다.")
    void findByCoordinate_gangnamStation_returnsGangnamGu() {
        // given
        double latitude = 37.4981;
        double longitude = 127.0285;

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(latitude, longitude);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().getZoneName()).isEqualTo("강남구");
    }

    @Test
    @DisplayName("성수동 좌표로 위치를 판정하면 성동구가 매칭된다.")
    void findByCoordinate_seongsuDong_returnsSeongdongGu() {
        // given
        double latitude = 37.5446;
        double longitude = 127.0560;

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(latitude, longitude);

        // then
        assertThat(result).isPresent();
        assertThat(result.get().getZoneName()).isEqualTo("성동구");
    }

    @Test
    @DisplayName("서울 외곽 좌표로 위치를 판정하면 빈 결과를 반환한다.")
    void findByCoordinate_outsideSeoul_returnsEmpty() {
        // given
        double latitude = 37.3947;
        double longitude = 127.1112;

        // when
        Optional<Zone> result = zoneMapper.findByCoordinate(latitude, longitude);

        // then
        assertThat(result).isEmpty();
    }

    private void executeZoneDataScript() {
        ResourceDatabasePopulator populator = new ResourceDatabasePopulator(
                new ClassPathResource("sql/zone-data.sql")
        );
        populator.execute(dataSource);
    }
}
