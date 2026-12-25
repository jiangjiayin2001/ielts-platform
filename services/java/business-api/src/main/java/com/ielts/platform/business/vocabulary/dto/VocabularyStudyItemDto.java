package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** One card of the daily study queue. */
public record VocabularyStudyItemDto(
        String wordId,
        String word,
        String phoneticUk,
        String phoneticUs,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String topic,
        String topicLabel,
        String cefr,
        String collocation,
        String illustrationUrl,
        String audioUkUrl,
        String audioUsUrl,
        boolean isNew,
        String dueAt,
        List<VocabularyDistractorDto> distractors
) {
}
