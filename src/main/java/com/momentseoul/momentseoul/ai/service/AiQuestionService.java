package com.momentseoul.momentseoul.ai.service;

import com.momentseoul.momentseoul.ai.controller.dto.response.AiAnswerPostResponse;
import com.momentseoul.momentseoul.ai.controller.dto.response.AiQuestionResponse;
import com.momentseoul.momentseoul.ai.domain.AiConversation;
import com.momentseoul.momentseoul.ai.domain.AiQuestion;
import com.momentseoul.momentseoul.ai.domain.AnswerIntent;
import com.momentseoul.momentseoul.ai.domain.ConversationTurn;
import com.momentseoul.momentseoul.ai.domain.Coordinate;
import com.momentseoul.momentseoul.ai.domain.Station;
import com.momentseoul.momentseoul.ai.domain.StationMentions;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.ai.infrastructure.AiConversationRepository;
import com.momentseoul.momentseoul.ai.infrastructure.AiQuestionUsageRepository;
import com.momentseoul.momentseoul.ai.mapper.AiPostMapper;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.Member;
import com.momentseoul.momentseoul.member.exception.MemberError;
import com.momentseoul.momentseoul.member.mapper.MemberMapper;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.time.Clock;
import java.time.Duration;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AiQuestionService {

    private static final int DAILY_LIMIT = 20;

    private final StationExtractor stationExtractor;
    private final ZoneService zoneService;
    private final AiPostMapper aiPostMapper;
    private final AiAnswerGenerator aiAnswerGenerator;
    private final AiQuestionUsageRepository aiQuestionUsageRepository;
    private final AiConversationRepository aiConversationRepository;
    private final MemberMapper memberMapper;
    private final Clock clock;

    // ===================== 동네 추천 Q&A =====================

    /**
     * LLM 응답을 기다리는 동안 DB 커넥션을 잡아 두지 않도록 트랜잭션을 걸지 않는다.
     */
    public AiQuestionResponse ask(Long memberId, Zone zone, String content, String conversationId) {
        // 1. 질문 길이 검증 (Domain)
        AiQuestion question = AiQuestion.create(content);

        // 2. 이전 대화 조회 → 없거나 만료됐으면 새 대화 시작
        AiConversation conversation = Optional.ofNullable(conversationId)
                .flatMap(id -> aiConversationRepository.find(memberId, zone.getZoneId(), id))
                .orElseGet(AiConversation::start);

        // 3. 답변 생성 후 안내 문구를 포함한 응답을 대화에 저장
        AiQuestionResponse response = answer(memberId, zone, question, conversation);
        List<Long> postIds = response.posts().stream().map(AiAnswerPostResponse::postId).toList();
        aiConversationRepository.save(
                memberId,
                zone.getZoneId(),
                conversation.append(new ConversationTurn(
                        question.getContent(), response.title(), response.description(), postIds)),
                Duration.ofMinutes(30)
        );
        return response;
    }

    // ===================== 내부 헬퍼 =====================

    private AiQuestionResponse answer(Long memberId, Zone zone, AiQuestion question, AiConversation conversation) {
        String conversationId = conversation.conversationId();
        LocalDate today = LocalDate.now(clock);

        // 1. 질문에서 역을 찾아 현재 Zone에 있는 역만 남긴다 → 하나도 없으면 LLM 호출 없이 안내
        StationMentions mentions = stationExtractor.extract(question.getContent());
        List<Station> stations = mentions.stations().stream()
                .filter(station -> isInZone(station, zone))
                .toList();
        if (stations.isEmpty() && !mentions.isEmpty()) {
            return mentions.stations().isEmpty()
                    ? AiQuestionResponse.stationNotFound(conversationId, remainingCount(memberId, today))
                    : AiQuestionResponse.stationOutOfZone(conversationId, zone.getZoneName(), remainingCount(memberId, today));
        }

        // 2. 최근 14일 게시글 최대 100건 조회 (역을 언급했으면 반경 500m 이내) → 없으면 LLM 호출 없이 안내
        List<Post> posts = findRecentPosts(zone.getZoneId(), stations);
        if (posts.isEmpty()) {
            return AiQuestionResponse.noRelatedPost(conversationId, remainingCount(memberId, today));
        }

        // 3. 사용 횟수를 먼저 차감하고 답변 생성 → 실패하면 횟수 복구
        GeneratedAnswer answer = generateWithinLimit(memberId, today, question, zone, stations, posts, conversation);

        // 4. 질문이 모호하면 근거 없이 되묻는다
        if (answer.intent() == AnswerIntent.CLARIFY) {
            return AiQuestionResponse.of(
                    conversationId, answer.title(), answer.description(), List.of(), remainingCount(memberId, today));
        }

        // 5. 조회한 게시글만 근거로 인정하고, 다른 추천을 원하면 이미 추천한 게시글은 제외
        //    → 유효한 근거가 없으면 답변을 사용하지 않음
        boolean alternative = answer.intent() == AnswerIntent.ALTERNATIVE;
        Set<Long> excludedPostIds = alternative ? conversation.recommendedPostIds() : Set.of();
        List<Post> evidences = findEvidences(answer.postIds(), posts, excludedPostIds);
        if (evidences.isEmpty() && !excludedPostIds.isEmpty()) {
            return AiQuestionResponse.noMorePost(conversationId, remainingCount(memberId, today));
        }
        if (evidences.isEmpty()) {
            return AiQuestionResponse.noRelatedPost(conversationId, remainingCount(memberId, today));
        }

        return AiQuestionResponse.of(
                conversationId,
                answer.title(),
                answer.description(),
                evidences.stream().map(this::toPostResponse).toList(),
                remainingCount(memberId, today)
        );
    }

    /**
     * 노선별 좌표가 여러 구에 걸친 역은 해당하는 모든 구에 있는 것으로 본다.
     */
    private boolean isInZone(Station station, Zone zone) {
        return station.coordinates().stream()
                .map(coordinate -> zoneService.findZone(coordinate.latitude(), coordinate.longitude()))
                .anyMatch(found -> found.filter(it -> it.getZoneId().equals(zone.getZoneId())).isPresent());
    }

    private List<Post> findRecentPosts(Long zoneId, List<Station> stations) {
        List<Coordinate> centers = stations.stream()
                .flatMap(station -> station.coordinates().stream())
                .toList();
        return aiPostMapper.findRecentPosts(zoneId, LocalDateTime.now(clock).minusDays(14), centers, 500, 100);
    }

    private GeneratedAnswer generateWithinLimit(
            Long memberId,
            LocalDate today,
            AiQuestion question,
            Zone zone,
            List<Station> stations,
            List<Post> posts,
            AiConversation conversation
    ) {
        if (!aiQuestionUsageRepository.increaseIfBelow(memberId, today, DAILY_LIMIT)) {
            throw new CoreException(AiError.DAILY_LIMIT_EXCEEDED);
        }
        try {
            List<String> stationNames = stations.stream().map(station -> station.name() + "역").toList();
            return aiAnswerGenerator.generate(
                    question.getContent(), zone.getZoneName(), stationNames, posts, conversation.turns());
        } catch (RuntimeException e) {
            aiQuestionUsageRepository.decrease(memberId, today);
            throw e;
        }
    }

    private List<Post> findEvidences(List<Long> postIds, List<Post> posts, Set<Long> excludedPostIds) {
        Map<Long, Post> postsById = posts.stream().collect(Collectors.toMap(Post::getPostId, Function.identity()));
        return postIds.stream()
                .filter(Objects::nonNull)
                .filter(postId -> !excludedPostIds.contains(postId))
                .distinct()
                .map(postsById::get)
                .filter(Objects::nonNull)
                .limit(5)
                .toList();
    }

    private AiAnswerPostResponse toPostResponse(Post post) {
        // 탈퇴 회원도 row는 남아 있으므로 조회된다
        Member author = memberMapper.findById(post.getMemberId())
                .orElseThrow(() -> new CoreException(MemberError.NOT_FOUND));
        return AiAnswerPostResponse.of(post, author, clock.getZone());
    }

    private int remainingCount(Long memberId, LocalDate today) {
        return Math.max(0, DAILY_LIMIT - aiQuestionUsageRepository.count(memberId, today));
    }
}