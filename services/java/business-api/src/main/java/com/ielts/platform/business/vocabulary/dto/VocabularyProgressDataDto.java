package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code GET /api/v1/vocabulary/progress}. */
public record VocabularyProgressDataDto(
        int totalWords,
        int learningCount,
        int masteredCount,
        int dueCount,
        int todayReviewedCount
) {
}
