package com.momentseoul.momentseoul.ai.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.BDDMockito.given;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;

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

class AiBriefingGeneratorTest {

    private final ChatModel chatModel = mock(ChatModel.class);
    private final AiBriefingGenerator aiBriefingGenerator =
            new AiBriefingGenerator(chatModel, JsonMapper.builder().build());

    @Test
    @DisplayName("LLM이 JSON 형식으로 답하면 앞뒤 공백을 제거한 브리핑 문장을 반환한다.")
    void generate_validJson_returnsSummary() {
        // given
        givenLlmReply("{\"summary\": \" 카페 이야기가 많아요. \"}");

        // when
        String summary = generate();

        // then
        assertThat(summary).isEqualTo("카페 이야기가 많아요.");
    }

    @Test
    @DisplayName("LLM에는 동네와 게시글 본문만 전달하고 작성 위치 좌표와 작성자는 전달하지 않는다.")
    void generate_sendsPostsWithoutCoordinates() {
        // given
        givenLlmReply("{\"summary\": \"요약\"}");

        // when
        generate();

        // then
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("강남구", "조용한 카페 {발견}")
                .doesNotContain("37.5045", "127.049", "latitude", "longitude", "memberId", "nickname");
    }

    @ParameterizedTest
    @ValueSource(strings = {"요약할 수 없습니다.", "{}", "{\"summary\": \" \"}"})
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
        assertThatThrownBy(this::generate)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
    }

    private String generate() {
        Post post = Post.create(1L, ResidentType.RESIDENT, 1L, "조용한 카페 {발견}", 37.5045, 127.0490);
        return aiBriefingGenerator.generate("강남구", List.of(post));
    }

    private void givenLlmReply(String reply) {
        given(chatModel.call(any(Prompt.class)))
                .willReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(reply)))));
    }
}
