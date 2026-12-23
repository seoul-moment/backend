package com.momentseoul.momentseoul.ai.domain;

import com.momentseoul.momentseoul.ai.exception.AiError;
import com.momentseoul.momentseoul.global.error.CoreException;
import lombok.AccessLevel;
import lombok.Getter;
import lombok.NoArgsConstructor;

@Getter
@NoArgsConstructor(access = AccessLevel.PROTECTED)
public class AiQuestion {

    private String content;

    public static AiQuestion create(String content) {
        validateContent(content);

        AiQuestion question = new AiQuestion();
        question.content = content.strip();
        return question;
    }

    public static void validateContent(String content) {
        if (content == null || content.isBlank()) {
            throw new CoreException(AiError.INVALID_QUESTION);
        }
        // 이모지 1개를 1자로 세기 위해 length() 대신 codePointCount()를 사용한다
        if (content.codePointCount(0, content.length()) > 200) {
            throw new CoreException(AiError.INVALID_QUESTION);
        }
    }
}