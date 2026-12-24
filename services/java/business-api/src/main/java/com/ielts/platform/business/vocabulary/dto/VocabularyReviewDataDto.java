package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code POST /api/v1/vocabulary/{wordId}/review}. */
public record VocabularyReviewDataDto(
        String wordId,
        int stage,
        String nextReviewAt,
        int correctCount,
        int wrongCount
) {
}
