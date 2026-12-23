package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

import com.momentseoul.momentseoul.ai.controller.dto.response.AiAnswerPostResponse;
import com.momentseoul.momentseoul.ai.controller.dto.response.AiQuestionResponse;
import com.momentseoul.momentseoul.ai.domain.AiConversation;
import com.momentseoul.momentseoul.ai.domain.AnswerIntent;
import com.momentseoul.momentseoul.ai.domain.ConversationTurn;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.ai.infrastructure.AiConversationRepository;
import com.momentseoul.momentseoul.ai.infrastructure.AiQuestionUsageRepository;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.post.domain.Post;
import com.momentseoul.momentseoul.support.FixedClockTestConfiguration;
import com.momentseoul.momentseoul.support.ServiceTest;
import com.momentseoul.momentseoul.zone.domain.Zone;
import com.momentseoul.momentseoul.zone.service.ZoneService;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;
import java.util.stream.IntStream;
import java.util.stream.LongStream;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import org.mockito.ArgumentCaptor;
import org.springframework.core.io.ClassPathResource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;

@ServiceTest
@RequiredArgsConstructor
class AiQuestionServiceTest {

    private static final Long MEMBER_ID = 1L;
    private static final LocalDateTime NOW = LocalDateTime.ofInstant(
            FixedClockTestConfiguration.FIXED_INSTANT, FixedClockTestConfiguration.ZONE);
    private static final LocalDate TODAY = NOW.toLocalDate();
    // 선릉역 / 선릉역에서 1km 넘게 떨어진 도산공원
    private static final double[] SEOLLEUNG = {37.5045, 127.0490};
    private static final double[] DOSAN_PARK = {37.5244, 127.0353};

    private final AiQuestionService aiQuestionService;
    private final AiQuestionUsageRepository aiQuestionUsageRepository;
    private final AiConversationRepository aiConversationRepository;
    private final ZoneService zoneService;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;

    @MockitoBean
    private AiAnswerGenerator aiAnswerGenerator;

    private Zone gangnam;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        gangnam = zoneService.verifyZone(SEOLLEUNG[0], SEOLLEUNG[1]);
        jdbcTemplate.update("""
                INSERT INTO member (member_id, email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES (?, 'a@test.com', '작성자', 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """, MEMBER_ID);
    }

    @Test
    @DisplayName("답변을 생성하면 LLM이 고른 순서대로 근거 게시글을 반환하고 남은 횟수가 1 줄어든다.")
    void ask_success_returnsAnswerWithEvidences() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        insertPost(2L, SEOLLEUNG, NOW.minusDays(2));
        givenAnswer(2L, 1L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null);

        // then
        assertThat(response.title()).isEqualTo("제목");
        assertThat(response.description()).isEqualTo("설명");
        assertThat(response.posts()).extracting(AiAnswerPostResponse::postId).containsExactly(2L, 1L);
        assertThat(response.posts().getFirst().authorNickname()).isEqualTo("작성자");
        assertThat(response.remainingCount()).isEqualTo(19);
        assertThat(aiQuestionUsageRepository.count(MEMBER_ID, TODAY)).isEqualTo(1);
    }

    @Test
    @DisplayName("역을 언급하지 않으면 14일이 지나지 않은 게시글을 모두 LLM에 전달한다.")
    void ask_withoutStation_usesRecentPosts() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(14));
        insertPost(2L, DOSAN_PARK, NOW.minusDays(1));
        insertPost(3L, SEOLLEUNG, NOW.minusDays(14).minusSeconds(1));
        givenAnswer(1L);

        // when
        aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null);

        // then
        assertThat(capturePostIds(List.of())).containsExactly(2L, 1L);
    }

    @Test
    @DisplayName("현재 Zone의 역을 언급하면 역 반경 500m 안의 게시글만 LLM에 전달한다.")
    void ask_withStation_usesPostsNearStation() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        insertPost(2L, DOSAN_PARK, NOW.minusDays(1));
        givenAnswer(1L);

        // when
        aiQuestionService.ask(MEMBER_ID, gangnam, "선릉 역 근처 카페 추천해줘", null);

        // then
        assertThat(capturePostIds(List.of("선릉역"))).containsExactly(1L);
    }

    @ParameterizedTest
    @CsvSource({"37.4981, 127.0285", "37.4837, 127.0324"})
    @DisplayName("노선별 좌표가 강남구와 서초구에 걸친 강남역은 두 구 모두에서 질문할 수 있다.")
    void ask_stationAcrossZones_isAllowedInEveryZone(double latitude, double longitude) {
        // given
        Zone zone = zoneService.verifyZone(latitude, longitude);
        insertPost(1L, zone.getZoneId(), new double[]{37.4975, 127.0279}, NOW.minusDays(1));
        givenAnswer(1L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, zone, "강남역 카페 추천해줘", null);

        // then
        assertThat(response.posts()).extracting(AiAnswerPostResponse::postId).containsExactly(1L);
    }

    @ParameterizedTest
    @CsvSource({
            "성수역 카페 추천해줘, 질문하신 역은 현재 위치한 동네에 있지 않습니다.",
            "호그와트역 카페 추천해줘, 질문하신 역을 찾을 수 없습니다."
    })
    @DisplayName("질문한 역이 현재 Zone에 없거나 찾을 수 없으면 LLM 호출과 횟수 차감 없이 안내한다.")
    void ask_unavailableStation_returnsGuideWithoutLlmCall(String question, String expectedTitle) {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, question, null);

        // then
        assertThat(response.title()).isEqualTo(expectedTitle);
        assertThat(response.posts()).isEmpty();
        assertThat(response.remainingCount()).isEqualTo(20);
        verifyLlmNotCalled();
    }

    @Test
    @DisplayName("조회된 게시글이 없으면 LLM 호출과 횟수 차감 없이 결과 없음을 안내한다.")
    void ask_noPost_returnsNoResultWithoutLlmCall() {
        // given
        insertPost(1L, DOSAN_PARK, NOW.minusDays(1));

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "선릉역 카페 추천해줘", null);

        // then
        assertThat(response.posts()).isEmpty();
        assertThat(response.remainingCount()).isEqualTo(20);
        verifyLlmNotCalled();
    }

    @Test
    @DisplayName("LLM이 조회하지 않은 게시글만 근거로 들면 답변을 사용하지 않고 결과 없음을 안내한다.")
    void ask_onlyInvalidEvidence_discardsAnswer() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(999L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null);

        // then
        assertThat(response.title()).isEqualTo("질문과 관련된 게시글을 찾지 못했습니다.");
        assertThat(response.posts()).isEmpty();
        assertThat(response.remainingCount()).isEqualTo(19);
    }

    @Test
    @DisplayName("LLM이 잘못되거나 중복된 ID를 섞어 보내면 유효한 게시글만 최대 5개 반환한다.")
    void ask_mixedEvidence_returnsAtMostFiveValidPosts() {
        // given
        LongStream.rangeClosed(1, 7).forEach(postId -> insertPost(postId, SEOLLEUNG, NOW.minusDays(1)));
        givenAnswer(999L, 7L, 7L, 6L, 5L, 4L, 3L, 2L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null);

        // then
        assertThat(response.posts()).extracting(AiAnswerPostResponse::postId).containsExactly(7L, 6L, 5L, 4L, 3L);
    }

    @Test
    @DisplayName("답변 생성에 실패하면 ANSWER_UNAVAILABLE 예외가 발생하고 차감한 횟수를 복구한다.")
    void ask_generationFails_restoresUsage() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        given(aiAnswerGenerator.generate(anyString(), anyString(), anyList(), anyList(), anyList()))
                .willThrow(new CoreException(AiError.ANSWER_UNAVAILABLE));

        // when & then
        assertThatThrownBy(() -> aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
        assertThat(aiQuestionUsageRepository.count(MEMBER_ID, TODAY)).isZero();
    }

    @Test
    @DisplayName("하루 20회를 모두 사용했으면 LLM 호출 없이 DAILY_LIMIT_EXCEEDED 예외가 발생한다.")
    void ask_dailyLimitReached_throwsException() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        IntStream.range(0, 20).forEach(i -> aiQuestionUsageRepository.increaseIfBelow(MEMBER_ID, TODAY, 20));

        // when & then
        assertThatThrownBy(() -> aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", null))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.DAILY_LIMIT_EXCEEDED);
        verifyLlmNotCalled();
        assertThat(aiQuestionUsageRepository.count(MEMBER_ID, TODAY)).isEqualTo(20);
    }

    @Test
    @DisplayName("응답의 대화 ID로 이어서 질문하면 이전 질문과 답변을 LLM에 전달한다.")
    void ask_withConversationId_sendsHistory() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(1L);
        String conversationId = askNew("엄마랑 갈 만한 곳").conversationId();

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "거기 더 알려줘", conversationId);

        // then
        assertThat(response.conversationId()).isEqualTo(conversationId);
        verify(aiAnswerGenerator).generate(eq("거기 더 알려줘"), anyString(), anyList(), anyList(),
                eq(List.of(new ConversationTurn("엄마랑 갈 만한 곳", "제목", "설명", List.of(1L)))));
        assertThat(findConversation(conversationId).turns()).extracting(ConversationTurn::question)
                .containsExactly("엄마랑 갈 만한 곳", "거기 더 알려줘");
    }

    @Test
    @DisplayName("다른 추천을 원하면 LLM이 다시 골라도 이미 추천한 게시글은 제외한다.")
    void ask_alternative_excludesRecommendedPosts() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        insertPost(2L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(1L);
        String conversationId = askNew("엄마랑 갈 만한 곳").conversationId();
        givenAnswer(AnswerIntent.ALTERNATIVE, 1L, 2L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "싫어 다른 곳", conversationId);

        // then
        assertThat(response.posts()).extracting(AiAnswerPostResponse::postId).containsExactly(2L);
    }

    @Test
    @DisplayName("이미 추천한 게시글 외에 추천할 글이 없으면 더 추천할 글이 없다고 안내한다.")
    void ask_alternativeWithoutNewPost_returnsNoMorePost() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(1L);
        String conversationId = askNew("엄마랑 갈 만한 곳").conversationId();
        givenAnswer(AnswerIntent.ALTERNATIVE, 1L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "싫어 다른 곳", conversationId);

        // then
        assertThat(response.title()).isEqualTo("더 추천할 게시글을 찾지 못했습니다.");
        assertThat(response.posts()).isEmpty();
        assertThat(response.remainingCount()).isEqualTo(18);
    }

    @Test
    @DisplayName("이전 추천을 자세히 물으면 이미 추천한 게시글을 다시 근거로 사용한다.")
    void ask_detail_reusesRecommendedPosts() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(1L);
        String conversationId = askNew("엄마랑 갈 만한 곳").conversationId();
        givenAnswer(AnswerIntent.DETAIL, 1L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "거기 더 알려줘", conversationId);

        // then
        assertThat(response.posts()).extracting(AiAnswerPostResponse::postId).containsExactly(1L);
    }

    @Test
    @DisplayName("질문이 모호하면 근거 게시글 없이 LLM이 되묻는 문장을 반환한다.")
    void ask_clarify_returnsQuestionWithoutPosts() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(AnswerIntent.CLARIFY);

        // when
        AiQuestionResponse response = askNew("음 별로");

        // then
        assertThat(response.title()).isEqualTo("제목");
        assertThat(response.posts()).isEmpty();
        assertThat(response.remainingCount()).isEqualTo(19);
    }

    @Test
    @DisplayName("조회되지 않는 대화 ID로 질문하면 에러 없이 새 대화를 시작한다.")
    void ask_unknownConversationId_startsNewConversation() {
        // given
        insertPost(1L, SEOLLEUNG, NOW.minusDays(1));
        givenAnswer(1L);

        // when
        AiQuestionResponse response = aiQuestionService.ask(MEMBER_ID, gangnam, "카페 추천해줘", "expired-id");

        // then
        assertThat(response.conversationId()).isNotBlank().isNotEqualTo("expired-id");
        assertThat(findConversation(response.conversationId()).turns()).hasSize(1);
    }

    @Test
    @DisplayName("역 안내처럼 LLM을 호출하지 않은 응답도 대화에 저장한다.")
    void ask_guideResponse_isSavedInConversation() {
        // given & when
        AiQuestionResponse response = askNew("성수역 카페 추천해줘");

        // then
        assertThat(findConversation(response.conversationId()).turns()).containsExactly(new ConversationTurn(
                "성수역 카페 추천해줘", response.title(), response.description(), List.of()));
    }

    private AiQuestionResponse askNew(String question) {
        return aiQuestionService.ask(MEMBER_ID, gangnam, question, null);
    }

    private AiConversation findConversation(String conversationId) {
        return aiConversationRepository.find(MEMBER_ID, gangnam.getZoneId(), conversationId).orElseThrow();
    }

    private void givenAnswer(Long... postIds) {
        givenAnswer(AnswerIntent.NEW, postIds);
    }

    private void givenAnswer(AnswerIntent intent, Long... postIds) {
        given(aiAnswerGenerator.generate(anyString(), anyString(), anyList(), anyList(), anyList()))
                .willReturn(new GeneratedAnswer(intent, "제목", "설명", List.of(postIds)));
    }

    private void verifyLlmNotCalled() {
        verify(aiAnswerGenerator, never()).generate(any(), any(), any(), any(), any());
    }

    private List<Long> capturePostIds(List<String> expectedStationNames) {
        ArgumentCaptor<List<Post>> posts = ArgumentCaptor.captor();
        verify(aiAnswerGenerator).generate(anyString(), eq("강남구"), eq(expectedStationNames), posts.capture(), eq(List.of()));
        return posts.getValue().stream().map(Post::getPostId).toList();
    }

    private void insertPost(Long postId, double[] coordinate, LocalDateTime createdAt) {
        insertPost(postId, gangnam.getZoneId(), coordinate, createdAt);
    }

    private void insertPost(Long postId, Long zoneId, double[] coordinate, LocalDateTime createdAt) {
        jdbcTemplate.update("""
                INSERT INTO post (post_id, member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                VALUES (?, ?, 'VISITOR', ?, '조용한 카페', ?, ?, 'ACTIVE', ?, ?)
                """, postId, MEMBER_ID, zoneId, coordinate[0], coordinate[1], createdAt, createdAt);
    }
}