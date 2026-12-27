package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/**
 * Per-tag learning / accuracy aggregate used by the weak-topic diagnosis.
 *
 * <p>{@code attempts} / {@code wrongAnswers} only count answers inside the requested window
 * (the last 30 days for the diagnosis), while {@code learned} / {@code mastered} /
 * {@code wrongWords} reflect the learner's current vocabulary state.
 */
public record VocabularyWeakTagRow(
        UUID tagId,
        String tag,
        int totalWords,
        int learned,
        int mastered,
        int wrongWords,
        int attempts,
        int wrongAnswers
) {
}