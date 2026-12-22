package com.momentseoul.momentseoul.zone.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.controller.dto.response.CurrentLocationResponse;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.mapper.ZoneMapper;
import java.sql.PreparedStatement;
import java.sql.Statement;
import java.time.LocalDateTime;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.support.GeneratedKeyHolder;
import org.springframework.jdbc.support.KeyHolder;

@ServiceTest
@RequiredArgsConstructor
class LocationServiceTest {

    // FixedClockTestConfiguration 기준 현재 시각: 2026-12-12 09:00 (KST)
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);

    private final LocationService locationService;
    private final ZoneMapper zoneMapper;
    private final JdbcTemplate jdbcTemplate;

    private Long zoneId;
    private Long otherZoneId;
    private Zone currentZone;

    @BeforeEach
    void setUp() {
        zoneId = insertZone("강남구");
        otherZoneId = insertZone("마포구");
        currentZone = zoneMapper.findById(zoneId).orElseThrow();
    }

    // ===================== getCurrentLocation: 서비스 지역 =====================

    @Test
    @DisplayName("비로그인 상태로 서울 내 Zone에서 조회하면 Zone 정보와 함께 residentType null을 반환한다.")
    void getCurrentLocation_anonymousInServiceArea_returnsZoneWithoutResidentType() {
        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(null, currentZone);

        // then
        assertThat(response.inServiceArea()).isTrue();
        assertThat(response.zoneId()).isEqualTo(zoneId);
        assertThat(response.zoneName()).isEqualTo("강남구");
        assertThat(response.residentType()).isNull();
    }

    @Test
    @DisplayName("등록 동네와 현재 Zone이 같은 회원이 조회하면 residentType RESIDENT를 반환한다.")
    void getCurrentLocation_memberInRegisteredZone_returnsResident() {
        // given
        Long memberId = insertMember("resident1", zoneId, "ACTIVE");

        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(memberId, currentZone);

        // then
        assertThat(response.inServiceArea()).isTrue();
        assertThat(response.zoneId()).isEqualTo(zoneId);
        assertThat(response.zoneName()).isEqualTo("강남구");
        assertThat(response.residentType()).isEqualTo(ResidentType.RESIDENT);
    }

    @Test
    @DisplayName("등록 동네와 현재 Zone이 다른 회원이 조회하면 residentType VISITOR를 반환한다.")
    void getCurrentLocation_memberInOtherZone_returnsVisitor() {
        // given
        Long memberId = insertMember("visitor1", otherZoneId, "ACTIVE");

        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(memberId, currentZone);

        // then
        assertThat(response.inServiceArea()).isTrue();
        assertThat(response.residentType()).isEqualTo(ResidentType.VISITOR);
    }

    @Test
    @DisplayName("등록 동네가 없는(서울 비거주) 회원이 서울 내 Zone에서 조회하면 residentType VISITOR를 반환한다.")
    void getCurrentLocation_memberWithoutRegisteredZone_returnsVisitor() {
        // given
        Long memberId = insertMember("nonresident", null, "ACTIVE");

        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(memberId, currentZone);

        // then
        assertThat(response.inServiceArea()).isTrue();
        assertThat(response.residentType()).isEqualTo(ResidentType.VISITOR);
    }

    // ===================== getCurrentLocation: 서비스 지역 밖 =====================

    @Test
    @DisplayName("비로그인 상태로 서울 밖에서 조회하면 inServiceArea false와 null Zone 정보, null residentType을 반환한다.")
    void getCurrentLocation_anonymousOutOfServiceArea_returnsOutOfServiceArea() {
        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(null, null);

        // then
        assertThat(response.inServiceArea()).isFalse();
        assertThat(response.zoneId()).isNull();
        assertThat(response.zoneName()).isNull();
        assertThat(response.residentType()).isNull();
    }

    @Test
    @DisplayName("로그인 회원이 서울 밖에서 조회하면 inServiceArea false와 null residentType을 반환한다.")
    void getCurrentLocation_memberOutOfServiceArea_returnsNullResidentType() {
        // given
        Long memberId = insertMember("resident1", zoneId, "ACTIVE");

        // when
        CurrentLocationResponse response = locationService.getCurrentLocation(memberId, null);

        // then
        assertThat(response.inServiceArea()).isFalse();
        assertThat(response.zoneId()).isNull();
        assertThat(response.zoneName()).isNull();
        assertThat(response.residentType()).isNull();
    }

    // ===================== getCurrentLocation: 실패 =====================

    @Test
    @DisplayName("존재하지 않는 회원 ID로 서울 내 Zone에서 조회하면 M_008 예외가 발생한다.")
    void getCurrentLocation_memberNotFound_throwsException() {
        // when & then
        assertThatThrownBy(() -> locationService.getCurrentLocation(999_999L, currentZone))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.NOT_FOUND);
    }

    @Test
    @DisplayName("탈퇴한 회원이 서울 내 Zone에서 조회하면 M_009 예외가 발생한다.")
    void getCurrentLocation_inactiveMember_throwsException() {
        // given
        Long memberId = insertMember("withdrawn", zoneId, "INACTIVE");

        // when & then
        assertThatThrownBy(() -> locationService.getCurrentLocation(memberId, currentZone))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(MemberError.INACTIVE_MEMBER);
    }

    // ===================== 테스트 데이터 헬퍼 =====================

    private Long insertZone(String zoneName) {
        return insertAndReturnKey(
                "INSERT INTO zone (zone_name, boundary) VALUES (?, ST_GeomFromText(?, 4326, 'axis-order=long-lat'))",
                zoneName,
                "MULTIPOLYGON(((127.00 37.40, 127.10 37.40, 127.10 37.55, 127.00 37.55, 127.00 37.40)))"
        );
    }

    private Long insertMember(String nickname, Long registeredZoneId, String status) {
        return insertAndReturnKey(
                """
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                                    zone_id, status, created_at, updated_at)
                VALUES (?, ?, ?, ?, ?, ?, ?, ?, ?, ?)
                """,
                nickname + "@momentseoul.com", nickname, "encoded-password", "/images/default-profile.png",
                "2000-01-01", "MALE", registeredZoneId, status, NOW, NOW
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
