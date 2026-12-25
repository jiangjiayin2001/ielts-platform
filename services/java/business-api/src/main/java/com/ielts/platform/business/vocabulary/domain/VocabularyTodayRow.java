package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Projection of one vocabulary word together with the learner's progress (null when the learner
 * has never reviewed the word).
 */
public record VocabularyTodayRow(
        UUID wordId,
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
        Instant nextReviewAt,
        boolean favorited
) {
}
