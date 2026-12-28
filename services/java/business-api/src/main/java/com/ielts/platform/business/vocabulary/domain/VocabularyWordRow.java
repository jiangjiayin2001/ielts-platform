package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_words}. */
public record VocabularyWordRow(
        UUID id,
        String word,
        String phonetic,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String tags,
        String level,
        Instant createdAt,
        Instant updatedAt
) {
}
