package com.ielts.platform.business.vocabulary.dto;

/**
 * One tag in the weak-topic diagnosis. {@code accuracyPercent} is {@code null} when the learner
 * has no recorded answers inside the diagnosis window (last 30 days) for this tag.
 */
public record VocabularyWeakTagDto(
        String tag,
        int totalWords,
        int learned,
        int mastered,
        int wrongWords,
        int attempts,
        int wrongAnswers,
        Integer accuracyPercent
) {
}