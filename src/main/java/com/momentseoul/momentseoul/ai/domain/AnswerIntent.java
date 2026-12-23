package com.momentseoul.momentseoul.ai.domain;

/**
 * 이전 대화를 참고해 LLM이 판단한 질문 의도.
 */
public enum AnswerIntent {
    /** 이전 대화와 관계없는 새 질문 */
    NEW,
    /** 이전 추천이 마음에 들지 않아 다른 추천을 원함 */
    ALTERNATIVE,
    /** 이전에 추천한 내용을 더 알고 싶어 함 */
    DETAIL,
    /** 원하는 것을 알 수 없어 되물어야 함 */
    CLARIFY
}
