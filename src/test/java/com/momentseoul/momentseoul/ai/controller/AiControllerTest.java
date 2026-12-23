package com.momentseoul.momentseoul.ai.controller;

import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.endsWith;
import static org.hamcrest.Matchers.not;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.momentseoul.momentseoul.ai.controller.dto.request.AiQuestionRequest;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.ai.infrastructure.AiQuestionUsageRepository;
import com.momentseoul.momentseoul.auth.util.JwtTokenProvider;
import com.momentseoul.momentseoul.global.error.CommonError;
import com.momentseoul.momentseoul.support.ApiTest;
import com.momentseoul.momentseoul.zone.exception.ZoneError;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.util.List;
import java.util.stream.IntStream;
import javax.sql.DataSource;
import lombok.RequiredArgsConstructor;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import org.springframework.core.io.ClassPathResource;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.init.ResourceDatabasePopulator;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import tools.jackson.databind.ObjectMapper;

@ApiTest
@RequiredArgsConstructor
class AiControllerTest {

    private static final Long MEMBER_ID = 1L;
    private static final ZoneId KST = ZoneId.of("Asia/Seoul");

    private final MockMvc mockMvc;
    private final JwtTokenProvider jwtTokenProvider;
    private final AiQuestionUsageRepository aiQuestionUsageRepository;
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final ObjectMapper objectMapper;

    @MockitoBean
    private ChatModel chatModel;

    @BeforeEach
    void setUp() {
        new ResourceDatabasePopulator(new ClassPathResource("sql/zone-data.sql")).execute(dataSource);
        LocalDateTime createdAt = LocalDateTime.now(KST).minusDays(1);
        jdbcTemplate.update("""
                INSERT INTO member (member_id, email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES (?, 'a@test.com', '작성자', 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """, MEMBER_ID);
        jdbcTemplate.update("""
                INSERT INTO post (post_id, member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                SELECT 1, ?, 'VISITOR', zone_id, '선릉역 조용한 카페', 37.5045, 127.0490, 'ACTIVE', ?, ?
                FROM zone WHERE zone_name = '강남구'
                """, MEMBER_ID, createdAt, createdAt);
    }

    @Test
    @DisplayName("브리핑을 조회하면 200 OK와 요약 문장·KST 생성 일시를 반환한다.")
    void getBriefing_success_returnsSummary() throws Exception {
        // given
        given(chatModel.call(any(Prompt.class))).willReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("{\"summary\": \"카페 이야기가 많아요.\"}")))));

        // when & then
        mockMvc.perform(authorized(briefing()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.summary").value("카페 이야기가 많아요."))
                .andExpect(jsonPath("$.data.generatedAt").value(endsWith("+09:00")));
    }

    @Test
    @DisplayName("브리핑 생성에 실패하면 503 상태와 AI_003 에러를 반환한다.")
    void getBriefing_llmFails_returns503() throws Exception {
        // given
        given(chatModel.call(any(Prompt.class))).willThrow(new IllegalStateException("timeout"));

        // when & then
        mockMvc.perform(authorized(briefing()))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value(AiError.ANSWER_UNAVAILABLE.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 브리핑을 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getBriefing_unauthenticated_returns401() throws Exception {
        // given & when & then
        mockMvc.perform(briefing())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 브리핑을 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getBriefing_missingLocationHeader_returns400() throws Exception {
        // given & when & then
        mockMvc.perform(authorized(get("/api/v1/ai/briefing")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("질문하면 200 OK와 답변·근거 게시글·남은 횟수를 반환하고 좌표는 포함하지 않는다.")
    void askQuestion_success_returnsAnswer() throws Exception {
        // given
        String reply = "{\"intent\": \"NEW\", \"title\": \"제목\", \"description\": \"설명\", \"postIds\": [1]}";
        given(chatModel.call(any(Prompt.class)))
                .willReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(reply)))));

        // when & then
        mockMvc.perform(authorized(ask("선릉역 근처 카페 추천해줘")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.conversationId").isNotEmpty())
                .andExpect(jsonPath("$.data.title").value("제목"))
                .andExpect(jsonPath("$.data.description").value("설명"))
                .andExpect(jsonPath("$.data.posts.length()").value(1))
                .andExpect(jsonPath("$.data.posts[0].postId").value(1))
                .andExpect(jsonPath("$.data.posts[0].authorNickname").value("작성자"))
                .andExpect(jsonPath("$.data.posts[0].residentType").value("VISITOR"))
                .andExpect(jsonPath("$.data.posts[0].content").value("선릉역 조용한 카페"))
                .andExpect(jsonPath("$.data.posts[0].createdAt").value(endsWith("+09:00")))
                .andExpect(jsonPath("$.data.remainingCount").value(19))
                .andExpect(content().string(not(containsString("latitude"))))
                .andExpect(content().string(not(containsString("longitude"))));
    }

    @Test
    @DisplayName("현재 Zone에 없는 역을 질문하면 200 OK와 안내 문구, 빈 게시글 목록을 반환한다.")
    void askQuestion_stationOutOfZone_returnsGuide() throws Exception {
        // given & when & then
        mockMvc.perform(authorized(ask("성수역 카페 추천해줘")))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.title").value("질문하신 역은 현재 위치한 동네에 있지 않습니다."))
                .andExpect(jsonPath("$.data.posts").isEmpty())
                .andExpect(jsonPath("$.data.remainingCount").value(20));
    }

    @Test
    @DisplayName("응답받은 대화 ID를 보내면 200 OK와 같은 대화 ID를 반환한다.")
    void askQuestion_withConversationId_keepsConversation() throws Exception {
        // given
        String body = mockMvc.perform(authorized(ask("성수역 카페 추천해줘")))
                .andReturn().getResponse().getContentAsString();
        String conversationId = objectMapper.readTree(body).at("/data/conversationId").asString();

        // when & then
        mockMvc.perform(authorized(ask("성수역 맛집 추천해줘", conversationId)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.data.conversationId").value(conversationId));
    }

    @Test
    @DisplayName("질문이 비어 있으면 400 상태와 AI_001 에러를 반환한다.")
    void askQuestion_blankQuestion_returns400() throws Exception {
        // given & when & then
        mockMvc.perform(authorized(ask(" ")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(AiError.INVALID_QUESTION.getCode()));
    }

    @Test
    @DisplayName("하루 질문 횟수를 모두 사용했으면 429 상태와 AI_002 에러를 반환한다.")
    void askQuestion_dailyLimitReached_returns429() throws Exception {
        // given
        LocalDate today = LocalDate.now(KST);
        IntStream.range(0, 20).forEach(i -> aiQuestionUsageRepository.increaseIfBelow(MEMBER_ID, today, 20));

        // when & then
        mockMvc.perform(authorized(ask("카페 추천해줘")))
                .andExpect(status().isTooManyRequests())
                .andExpect(jsonPath("$.error.code").value(AiError.DAILY_LIMIT_EXCEEDED.getCode()));
    }

    @Test
    @DisplayName("LLM 호출에 실패하면 503 상태와 AI_003 에러를 반환한다.")
    void askQuestion_llmFails_returns503() throws Exception {
        // given
        given(chatModel.call(any(Prompt.class))).willThrow(new IllegalStateException("timeout"));

        // when & then
        mockMvc.perform(authorized(ask("카페 추천해줘")))
                .andExpect(status().isServiceUnavailable())
                .andExpect(jsonPath("$.error.code").value(AiError.ANSWER_UNAVAILABLE.getCode()));
    }

    @Test
    @DisplayName("인증 토큰 없이 질문하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void askQuestion_unauthenticated_returns401() throws Exception {
        // given & when & then
        mockMvc.perform(ask("카페 추천해줘"))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 질문하면 400 상태와 Z_001 에러를 반환한다.")
    void askQuestion_missingLocationHeader_returns400() throws Exception {
        // given
        MockHttpServletRequestBuilder request = post("/api/v1/ai/questions")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AiQuestionRequest("카페 추천해줘", null)));

        // when & then
        mockMvc.perform(authorized(request))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    @Test
    @DisplayName("인기 장소를 조회하면 200 OK와 장소 이름·언급 게시글 수를 반환한다.")
    void getPopularPlaces_success_returnsPlaces() throws Exception {
        // given
        jdbcTemplate.update("""
                INSERT INTO member (email, nickname, password, profile_image_url, birth_date, gender,
                status, created_at, updated_at)
                VALUES ('other@test.com', '다른작성자', 'encoded', '/images/default-profile.png', '2000-01-01', 'MALE',
                'ACTIVE', NOW(), NOW())
                """);
        jdbcTemplate.update("""
                INSERT INTO post (member_id, resident_type, zone_id, content, latitude, longitude,
                status, created_at, updated_at)
                SELECT member_id, 'VISITOR', (SELECT zone_id FROM zone WHERE zone_name = '강남구'), '도산공원 산책',
                37.5244, 127.0353, 'ACTIVE', ?, ?
                FROM member
                """, LocalDateTime.now(), LocalDateTime.now());
        given(chatModel.call(any(Prompt.class))).willReturn(new ChatResponse(
                List.of(new Generation(new AssistantMessage("{\"names\": [\"도산공원\"]}")))));

        // when & then
        mockMvc.perform(authorized(popularPlaces()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.result").value("SUCCESS"))
                .andExpect(jsonPath("$.data.places.length()").value(1))
                .andExpect(jsonPath("$.data.places[0].name").value("도산공원"))
                .andExpect(jsonPath("$.data.places[0].postCount").value(2));
    }

    @Test
    @DisplayName("인증 토큰 없이 인기 장소를 조회하면 401 상태와 UNAUTHORIZED 에러를 반환한다.")
    void getPopularPlaces_unauthenticated_returns401() throws Exception {
        // given & when & then
        mockMvc.perform(popularPlaces())
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.error.code").value(CommonError.UNAUTHORIZED.getCode()));
    }

    @Test
    @DisplayName("위치 헤더 없이 인기 장소를 조회하면 400 상태와 Z_001 에러를 반환한다.")
    void getPopularPlaces_missingLocationHeader_returns400() throws Exception {
        // given & when & then
        mockMvc.perform(authorized(get("/api/v1/ai/popular-places")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.error.code").value(ZoneError.MISSING_LOCATION_HEADER.getCode()));
    }

    private MockHttpServletRequestBuilder popularPlaces() {
        return get("/api/v1/ai/popular-places")
                .header("X-Latitude", "37.4981")
                .header("X-Longitude", "127.0285");
    }

    private MockHttpServletRequestBuilder briefing() {
        return get("/api/v1/ai/briefing")
                .header("X-Latitude", "37.4981")
                .header("X-Longitude", "127.0285");
    }

    private MockHttpServletRequestBuilder ask(String question) {
        return ask(question, null);
    }

    private MockHttpServletRequestBuilder ask(String question, String conversationId) {
        return post("/api/v1/ai/questions")
                .header("X-Latitude", "37.4981")
                .header("X-Longitude", "127.0285")
                .contentType(MediaType.APPLICATION_JSON)
                .content(objectMapper.writeValueAsString(new AiQuestionRequest(question, conversationId)));
    }

    private MockHttpServletRequestBuilder authorized(MockHttpServletRequestBuilder request) {
        return request.header(HttpHeaders.AUTHORIZATION, "Bearer " + jwtTokenProvider.issueAccessToken(MEMBER_ID));
    }
}