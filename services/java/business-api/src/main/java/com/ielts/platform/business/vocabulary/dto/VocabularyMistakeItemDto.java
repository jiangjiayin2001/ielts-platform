package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** One word of the mistake book ({@code GET /api/v1/vocabulary/notebook/mistakes}). */
public record VocabularyMistakeItemDto(
        String wordId,
        String word,
        String phonetic,
        String meaningZh,
        String meaningEn,
        String collocation,
        String exampleSentence,
        String exampleTranslation,
        String cefr,
        String audioUkUrl,
        String audioUsUrl,
        String illustrationUrl,
        int wrongCount,
        int correctStreak,
        String lastWrongAt,
        String lastReviewedAt,
        boolean mastered,
        boolean favorited,
        List<String> tags
) {
}