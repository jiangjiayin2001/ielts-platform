package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Projection of a vocabulary word joined with the learner's FSRS state (state/stability/dueAt are
 * {@code null} when the learner has never studied the word).
 */
public record VocabularyStudyWordRow(
        UUID wordId,
        String word,
        String phoneticUk,
        String phoneticUs,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String topic,
        String cefr,
        String collocation,
        String illustrationUrl,
        String audioUkUrl,
        String audioUsUrl,
        String state,
        Double stability,
        Instant dueAt
) {
}
