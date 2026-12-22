package com.momentseoul.momentseoul.ai.infrastructure;

import static org.assertj.core.api.Assertions.assertThat;

import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import com.momentseoul.momentseoul.support.RepositoryTest;
import java.time.Duration;
import java.util.List;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;

@RepositoryTest
@RequiredArgsConstructor
class PopularPlaceRepositoryTest {

    private final PopularPlaceRepository popularPlaceRepository;
    private final StringRedisTemplate redisTemplate;

    @Test
    @DisplayName("인기 장소를 저장하면 같은 순서로 다시 조회할 수 있고 TTL이 설정된다.")
    void save_places_areStoredWithTtl() {
        // given
        List<PopularPlace> places = List.of(new PopularPlace("서울숲", 3), new PopularPlace("대림창고", 2));
        Duration ttl = Duration.ofMinutes(30);

        // when
        popularPlaceRepository.save(1L, places, ttl);

        // then
        assertThat(popularPlaceRepository.findByZoneId(1L)).contains(places);
        assertThat(redisTemplate.getExpire("ai:popular-places:1", TimeUnit.SECONDS))
                .isPositive()
                .isLessThanOrEqualTo(ttl.toSeconds());
    }

    @Test
    @DisplayName("빈 목록을 저장하면 저장되지 않은 상태와 구분되는 빈 목록을 반환한다.")
    void findByZoneId_savedEmptyList_returnsEmptyList() {
        // given
        popularPlaceRepository.save(1L, List.of(), Duration.ofMinutes(30));

        // when & then
        assertThat(popularPlaceRepository.findByZoneId(1L)).contains(List.of());
    }

    @Test
    @DisplayName("다른 Zone의 결과만 저장되어 있으면 빈 값을 반환한다.")
    void findByZoneId_otherZonePlaces_returnsEmpty() {
        // given
        popularPlaceRepository.save(1L, List.of(new PopularPlace("서울숲", 3)), Duration.ofMinutes(30));

        // when & then
        assertThat(popularPlaceRepository.findByZoneId(2L)).isEmpty();
    }
}
