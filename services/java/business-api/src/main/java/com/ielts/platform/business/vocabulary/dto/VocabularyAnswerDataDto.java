package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code POST /api/v1/vocabulary/study/answer}. */
public record VocabularyAnswerDataDto(
        String state,
        double stability,
        double difficulty,
        int intervalDays,
        String dueAt
) {
}
