package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.momentseoul.momentseoul.ai.controller.dto.response.PopularPlaceResponse;
import com.momentseoul.momentseoul.ai.controller.dto.response.PopularPlacesResponse;
import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.ai.infrastructure.PopularPlaceRepository;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Arrays;
import java.util.List;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ServiceTest
@RequiredArgsConstructor
class PopularPlaceServiceTest {

    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);

    private final PopularPlaceService popularPlaceService;
    private final PopularPlaceRepository popularPlaceRepository;
    private final ZoneService zoneService;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    @MockitoBean
    private AiPlaceExtractor aiPlaceExtractor;

    private Zone seongdong;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        seongdong = zoneService.verifyZone(37.5444, 127.0374);
        insertMember(1L);
        insertMember(2L);
    }

    @Test
    @DisplayName("LLM이 찾은 장소를 언급 게시글이 많은 순으로 반환하고 Redis에 저장한다.")
    void getPopularPlaces_notCached_returnsPlacesOrderedByPostCount() {
        // given
        insertPost(1L, "대림창고 커피", NOW.minusDays(1));
        insertPost(2L, "대림창고 다녀옴", NOW.minusDays(1));
        insertPost(1L, "서울숲 산책", NOW.minusDays(2));
        insertPost(2L, "서울숲 단풍", NOW.minusDays(2));
        insertPost(2L, "서울숲 피크닉", NOW.minusDays(3));
        givenNames("대림창고", " 서울숲 ", "서울숲");

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).containsExactly(
                new PopularPlaceResponse("서울숲", 3), new PopularPlaceResponse("대림창고", 2));
        assertThat(popularPlaceRepository.findByZoneId(seongdong.getZoneId()))
                .contains(List.of(new PopularPlace("서울숲", 3), new PopularPlace("대림창고", 2)));
    }

    @Test
    @DisplayName("한 회원만 언급한 장소와 본문에 없는 장소, 한 글자 이름은 제외한다.")
    void getPopularPlaces_unqualifiedNames_areExcluded() {
        // given
        insertPost(1L, "응봉산 야경", NOW.minusDays(1));
        insertPost(1L, "응봉산 산책", NOW.minusDays(2));
        insertPost(2L, "뒷산 산책", NOW.minusDays(2));
        givenNames("응봉산", "없는 카페", "산", null);

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).isEmpty();
    }

    @Test
    @DisplayName("조건에 맞는 장소가 6개여도 5개까지만 반환한다.")
    void getPopularPlaces_moreThanFive_returnsFive() {
        // given
        String content = "장소1 장소2 장소3 장소4 장소5 장소6";
        insertPost(1L, content, NOW.minusDays(1));
        insertPost(2L, content, NOW.minusDays(1));
        givenNames(content.split(" "));

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).hasSize(5);
    }

    @Test
    @DisplayName("14일이 지난 게시글의 언급은 세지 않는다.")
    void getPopularPlaces_oldPosts_areNotCounted() {
        // given
        insertPost(1L, "서울숲 산책", NOW.minusDays(14));
        insertPost(2L, "서울숲 단풍", NOW.minusDays(14).minusSeconds(1));
        givenNames("서울숲");

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).isEmpty();
    }

    @Test
    @DisplayName("저장된 결과가 있으면 LLM을 호출하지 않고 저장된 결과를 반환한다.")
    void getPopularPlaces_cached_returnsCachedWithoutLlm() {
        // given
        insertPost(1L, "대림창고 커피", NOW.minusDays(1));
        popularPlaceRepository.save(
                seongdong.getZoneId(), List.of(new PopularPlace("서울숲", 3)), Duration.ofMinutes(20));

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).containsExactly(new PopularPlaceResponse("서울숲", 3));
        verify(aiPlaceExtractor, never()).extract(anyString(), anyList());
    }

    @Test
    @DisplayName("최근 게시글이 없으면 LLM을 호출하지 않고 빈 목록을 반환하며 저장하지 않는다.")
    void getPopularPlaces_noRecentPost_returnsEmptyWithoutSaving() {
        // given (게시글 없음)

        // when
        PopularPlacesResponse response = popularPlaceService.getPopularPlaces(seongdong);

        // then
        assertThat(response.places()).isEmpty();
        assertThat(popularPlaceRepository.findByZoneId(seongdong.getZoneId())).isEmpty();
        verify(aiPlaceExtractor, never()).extract(anyString(), anyList());
    }

    @Test
    @DisplayName("장소 추출에 실패하면 ANSWER_UNAVAILABLE 예외가 발생하고 저장하지 않는다.")
    void getPopularPlaces_extractionFails_throwsExceptionWithoutSaving() {
        // given
        insertPost(1L, "서울숲 산책", NOW.minusDays(1));
        given(aiPlaceExtractor.extract(anyString(), anyList()))
                .willThrow(new CoreException(AiError.ANSWER_UNAVAILABLE));

        // when & then
        assertThatThrownBy(() -> popularPlaceService.getPopularPlaces(seongdong))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
        assertThat(popularPlaceRepository.findByZoneId(seongdong.getZoneId())).isEmpty();
    }

    private void givenNames(String... names) {
        given(aiPlaceExtractor.extract(anyString(), anyList())).willReturn(Arrays.asList(names));
    }

    private void insertMember(Long memberId) {
        jdbcTemplate.update("""
                INSERT INTO member (member_id, email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES (?, ?, ?, 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """, memberId, "member" + memberId + "@test.com", "작성자" + memberId);
    }

    private void insertPost(Long memberId, String content, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                VALUES (?, 'VISITOR', ?, ?, 37.5444, 127.0374, 'ACTIVE', ?, ?)
                """, memberId, seongdong.getZoneId(), content, createdAt, createdAt);
    }
}
