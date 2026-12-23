package com.momentseoul.momentseoul.ai.service;

import com.momentseoul.momentseoul.ai.controller.dto.response.PopularPlacesResponse;
import com.momentseoul.momentseoul.ai.domain.PopularPlace;
import com.momentseoul.momentseoul.ai.infrastructure.PopularPlaceRepository;
import com.momentseoul.momentseoul.ai.mapper.AiPostMapper;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.zone.domain.Zone;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.Comparator;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.stream.Stream;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PopularPlaceService {

    private final PopularPlaceRepository popularPlaceRepository;
    private final AiPostMapper aiPostMapper;
    private final AiPlaceExtractor aiPlaceExtractor;
    private final Clock clock;

    // ===================== 동네 인기 장소 =====================

    /**
     * LLM 응답을 기다리는 동안 DB 커넥션을 잡아 두지 않도록 트랜잭션을 걸지 않는다.
     */
    public PopularPlacesResponse getPopularPlaces(Zone zone) {
        // 1. 저장된 결과가 있으면 LLM 호출 없이 반환
        Optional<List<PopularPlace>> cached = popularPlaceRepository.findByZoneId(zone.getZoneId());
        if (cached.isPresent()) {
            return PopularPlacesResponse.of(cached.get());
        }

        // 2. 최근 14일 게시글 최대 100건 조회 → 없으면 LLM 호출 없이 빈 목록 (새 글이 바로 반영되도록 저장하지 않음)
        List<Post> posts = aiPostMapper.findRecentPosts(
                zone.getZoneId(), LocalDateTime.now(clock).minusDays(14), List.of(), 0, 100);
        if (posts.isEmpty()) {
            return PopularPlacesResponse.of(List.of());
        }

        // 3. LLM이 찾은 장소 이름을 본문에서 직접 세어 순위를 정하고 30분 동안 저장
        List<PopularPlace> places = rankPlaces(aiPlaceExtractor.extract(zone.getZoneName(), posts), posts);
        popularPlaceRepository.save(zone.getZoneId(), places, Duration.ofMinutes(30));
        return PopularPlacesResponse.of(places);
    }

    /**
     * 서로 다른 회원 2명 이상이 언급한 장소를 언급 게시글이 많은 순으로 최대 5개 고른다.
     * 본문에 없는 이름은 언급 회원이 0명이므로 제외된다.
     */
    private List<PopularPlace> rankPlaces(List<String> names, List<Post> posts) {
        return names.stream()
                .filter(Objects::nonNull)
                .map(String::strip)
                // 한 글자 이름은 다른 단어에도 포함되어 언급 수를 셀 수 없다
                .filter(name -> name.length() >= 2)
                .distinct()
                .filter(name -> mentions(name, posts).map(Post::getMemberId).distinct().count() >= 2)
                .map(name -> new PopularPlace(name, (int) mentions(name, posts).count()))
                .sorted(Comparator.comparingInt(PopularPlace::postCount).reversed())
                .limit(5)
                .toList();
    }

    private Stream<Post> mentions(String name, List<Post> posts) {
        return posts.stream().filter(post -> post.getContent().contains(name));
    }
}
