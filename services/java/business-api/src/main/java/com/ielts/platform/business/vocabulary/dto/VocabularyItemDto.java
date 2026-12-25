package com.ielts.platform.business.vocabulary.dto;

/** One word card returned by {@code GET /api/v1/vocabulary/today}. */
public record VocabularyItemDto(
        String wordId,
        String word,
        String phonetic,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String tags,
        String level,
        int stage,
        boolean dueNow,
        boolean favorited
) {
}
