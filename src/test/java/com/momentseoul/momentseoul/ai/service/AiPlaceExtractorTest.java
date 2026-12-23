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

class AiPlaceExtractorTest {

    private final ChatModel chatModel = mock(ChatModel.class);
    private final AiPlaceExtractor aiPlaceExtractor = new AiPlaceExtractor(chatModel, JsonMapper.builder().build());

    @Test
    @DisplayName("LLM이 JSON 형식으로 답하면 장소 이름 목록을 반환한다.")
    void extract_validJson_returnsNames() {
        // given
        givenLlmReply("{\"names\": [\"서울숲\", \"대림창고\"]}");

        // when
        List<String> names = extract();

        // then
        assertThat(names).containsExactly("서울숲", "대림창고");
    }

    @Test
    @DisplayName("LLM에는 동네와 게시글 본문만 전달하고 작성 위치 좌표와 작성자는 전달하지 않는다.")
    void extract_sendsPostsWithoutCoordinates() {
        // given
        givenLlmReply("{\"names\": []}");

        // when
        extract();

        // then
        ArgumentCaptor<Prompt> prompt = ArgumentCaptor.forClass(Prompt.class);
        verify(chatModel).call(prompt.capture());
        assertThat(prompt.getValue().getUserMessage().getText())
                .contains("성동구", "서울숲 {산책}")
                .doesNotContain("37.5444", "127.0374", "latitude", "longitude", "memberId", "nickname");
    }

    @ParameterizedTest
    @ValueSource(strings = {"장소가 없습니다.", "{}"})
    @DisplayName("LLM 답변이 약속한 형식이 아니면 ANSWER_UNAVAILABLE 예외가 발생한다.")
    void extract_invalidFormat_throwsException(String reply) {
        // given
        givenLlmReply(reply);

        // when & then
        assertAnswerUnavailable();
    }

    @Test
    @DisplayName("LLM 호출이 실패하면 ANSWER_UNAVAILABLE 예외가 발생한다.")
    void extract_callFails_throwsException() {
        // given
        given(chatModel.call(any(Prompt.class))).willThrow(new IllegalStateException("timeout"));

        // when & then
        assertAnswerUnavailable();
    }

    private void assertAnswerUnavailable() {
        assertThatThrownBy(this::extract)
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.ANSWER_UNAVAILABLE);
    }

    private List<String> extract() {
        Post post = Post.create(1L, ResidentType.RESIDENT, 1L, "서울숲 {산책}", 37.5444, 127.0374);
        return aiPlaceExtractor.extract("성동구", List.of(post));
    }

    private void givenLlmReply(String reply) {
        given(chatModel.call(any(Prompt.class)))
                .willReturn(new ChatResponse(List.of(new Generation(new AssistantMessage(reply)))));
    }
}
