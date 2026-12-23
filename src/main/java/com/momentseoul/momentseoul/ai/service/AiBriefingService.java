package com.momentseoul.momentseoul.ai.service;

import com.momentseoul.momentseoul.ai.controller.dto.response.AiBriefingResponse;
import com.momentseoul.momentseoul.ai.domain.AiBriefing;
import com.momentseoul.momentseoul.ai.infrastructure.AiBriefingRepository;
import com.momentseoul.momentseoul.ai.mapper.AiPostMapper;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.zone.domain.Zone;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiBriefingService {

    private final AiBriefingRepository aiBriefingRepository;
    private final AiPostMapper aiPostMapper;
    private final AiBriefingGenerator aiBriefingGenerator;
    private final Clock clock;

    // ===================== 동네 브리핑 =====================

    /**
     * LLM 응답을 기다리는 동안 DB 커넥션을 잡아 두지 않도록 트랜잭션을 걸지 않는다.
     */
    public AiBriefingResponse getBriefing(Zone zone) {
        // 1. 저장된 브리핑이 있으면 LLM 호출 없이 반환
        Optional<AiBriefing> cached = aiBriefingRepository.findByZoneId(zone.getZoneId());
        if (cached.isPresent()) {
            return AiBriefingResponse.of(cached.get(), clock.getZone());
        }

        // 2. 최근 7일 게시글 최대 50건 조회 → 없으면 LLM 호출 없이 안내 (새 글이 바로 반영되도록 저장하지 않음)
        LocalDateTime now = LocalDateTime.now(clock);
        List<Post> posts = aiPostMapper.findRecentPosts(zone.getZoneId(), now.minusDays(7), List.of(), 0, 50);
        if (posts.isEmpty()) {
            return AiBriefingResponse.of(new AiBriefing("아직 동네에 올라온 이야기가 없어요.", now), clock.getZone());
        }

        // 3. 브리핑을 생성해 30분 동안 저장
        AiBriefing briefing = new AiBriefing(aiBriefingGenerator.generate(zone.getZoneName(), posts), now);
        aiBriefingRepository.save(zone.getZoneId(), briefing, Duration.ofMinutes(30));
        return AiBriefingResponse.of(briefing, clock.getZone());
    }
}
