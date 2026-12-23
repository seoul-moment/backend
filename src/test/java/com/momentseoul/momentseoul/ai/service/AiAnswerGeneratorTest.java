package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

import com.momentseoul.momentseoul.ai.domain.AnswerIntent;
import com.momentseoul.momentseoul.ai.domain.ConversationTurn;
import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.global.error.CoreException;
import com.momentseoul.momentseoul.member.domain.ResidentType;
import com.momentseoul.momentseoul.post.domain.Post;
import java.util.List;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.ValueSource;
import org.mockito.ArgumentCaptor;
import org.springframework.ai.chat.messages.AssistantMessage;
import org.springframework.ai.chat.model.ChatModel;
import org.springframework.ai.chat.model.ChatResponse;
import org.springframework.ai.chat.model.Generation;
import org.springframework.ai.chat.prompt.Prompt;
import tools.jackson.databind.json.JsonMapper;

class AiAnswerGeneratorTest {

    private final ChatModel chatModel = mock(ChatModel.class);
    private final AiAnswerGenerator aiAnswerGenerator = new AiAnswerGenerator(chatModel, JsonMapper.builder().build());

    @Test
    @DisplayName("LLM이 JSON 형식으로 답하면 제목·설명·근거 게시글 ID를 반환한다.")
    void generate_validJson_returnsAnswer() {
        // given
        givenLlmReply("{\"intent\": \"NEW\", \"title\": \"제목\", \"description\": \"설명\", \"postIds\": [3, 1]}");

        // when
        GeneratedAnswer answer = generate("카페 추천해줘");

        // then
        assertThat(answer).isEqualTo(new GeneratedAnswer(AnswerIntent.NEW, "제목", "설명", List.of(3L, 1L)));
    }

    @Test
    @DisplayName("LLM에는 질문·동네·역·게시글 본문만 전달하고 작성 위치 좌표는 전달하지 않는다.")
    void generate_sendsPostsWithoutCoordinates() {
        // given
        givenLlmReply("{\"intent\": \"NEW\", \"title\": \"\", \"description\": \"\", \"postIds\": []}");

        // when
        generate("{중괄호} \"따옴표\" 카페");

        // then
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("{중괄호} \\\"따옴표\\\" 카페", "강남구", "선릉역", "조용한 카페 {발견}")
                .doesNotContain("37.5045", "127.049", "latitude", "longitude", "memberId", "nickname");
    }

    @Test
    @DisplayName("이전 대화가 있으면 이전 질문·답변·근거 게시글 ID를 LLM에 함께 전달한다.")
    void generate_withHistory_sendsPreviousTurns() {
        // given
        givenLlmReply("{\"intent\": \"ALTERNATIVE\", \"title\": \"제목\", \"description\": \"설명\", \"postIds\": [1]}");

        // when
        GeneratedAnswer answer = generate("싫어 다른 곳",
                new ConversationTurn("엄마랑 갈 만한 곳", "공원을 추천해요", "산책하기 좋아요", List.of(77L)));

        // then
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("싫어 다른 곳", "엄마랑 갈 만한 곳", "공원을 추천해요", "산책하기 좋아요", "77");
        assertThat(answer.intent()).isEqualTo(AnswerIntent.ALTERNATIVE);
    }

    @ParameterizedTest
    @ValueSource(strings = {
            "죄송하지만 답변할 수 없습니다.",
            "{\"intent\": \"NEW\", \"title\": \"제목\", \"description\": \"설명\"}",
            "{\"intent\": \"NEW\", \"title\": \"\", \"description\": \"설명\", \"postIds\": [1]}",
            "{\"intent\": \"NEW\", \"title\": \"제목\", \"postIds\": [1]}",
            "{\"title\": \"제목\", \"description\": \"설명\", \"postIds\": [1]}",
            "{\"intent\": \"OTHER\", \"title\": \"제목\", \"description\": \"설명\", \"postIds\": [1]}",
            "{\"intent\": \"CLARIFY\", \"title\": \"\", \"description\": \"\", \"postIds\": []}"
    })
    @DisplayName("LLM 답변이 약속한 형식이 아니면 ANSWER_UNAVAILABLE 예외가 발생한다.")
    void generate_invalidFormat_throwsException(String reply) {
        // given
        givenLlmReply(reply);

        // when & then
        assertAnswerUnavailable();
    }

    @Test
    @DisplayName("LLM 호출이 실패하면 ANSWER_UNAVAILABLE 예외가 발생한다.")
    void generate_callFails_throwsException() {
        // given
        given(chatModel.call(any(Prompt.class))).willThrow(new IllegalStateException("timeout"));

        // when & then
        assertAnswerUnavailable();
    }

    private void assertAnswerUnavailable() {
        assertThatThrownBy(() -> generate("카페 추천해줘"))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
    }

    private GeneratedAnswer generate(String question, ConversationTurn... history) {
        Post post = Post.create(1L, ResidentType.RESIDENT, 1L, "조용한 카페 {발견}", 37.5045, 127.0490);
        return aiAnswerGenerator.generate(question, "강남구", List.of("선릉역"), List.of(post), List.of(history));
    }

    private void givenLlmReply(String reply) {
        given(chatModel.call(any(Prompt.class)))
                .willReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(reply)))));
    }
}