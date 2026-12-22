package com.momentseoul.momentseoul.ai.domain;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.global.error.CoreException;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.NullSource;
import org.junit.jupiter.params.provider.ValueSource;

class AiQuestionTest {

    @Test
    @DisplayName("이모지를 포함한 200자 질문을 생성하면 이모지를 1자로 세어 허용한다.")
    void create_200CharactersWithEmoji_createsQuestion() {
        // given
        String content = "가".repeat(199) + "🍜";

        // when
        AiQuestion question = AiQuestion.create(content);

        // then
        assertThat(question.getContent()).isEqualTo(content);
    }

    @Test
    @DisplayName("질문이 200자를 초과하면 INVALID_QUESTION 예외가 발생한다.")
    void create_201Characters_throwsException() {
        // given
        String content = "가".repeat(201);

        // when & then
        assertThatThrownBy(() -> AiQuestion.create(content))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.INVALID_QUESTION);
    }

    @ParameterizedTest
    @NullSource
    @ValueSource(strings = {"", "   "})
    @DisplayName("질문이 비어 있으면 INVALID_QUESTION 예외가 발생한다.")
    void create_blank_throwsException(String content) {
        // given & when & then
        assertThatThrownBy(() -> AiQuestion.create(content))
                .isInstanceOf(CoreException.class)
                .extracting(e -> ((CoreException) e).getErrorCode())
                .isEqualTo(AiError.INVALID_QUESTION);
    }
}