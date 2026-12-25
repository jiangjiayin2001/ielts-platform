package com.ielts.platform.business.vocabulary.domain;

/** Per-tag answers inside one report period (weekly / monthly weak topics). */
public record VocabularyPeriodTagRow(
        String tag,
        int attempts,
        int wrongAnswers
) {
}