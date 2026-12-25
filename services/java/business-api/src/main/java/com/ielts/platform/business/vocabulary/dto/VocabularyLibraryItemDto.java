package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** One word card of the vocabulary library browser. */
public record VocabularyLibraryItemDto(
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
        String state,
        double stability,
        boolean mastered,
        List<String> tags
) {
}
