package com.ielts.platform.business.vocabulary.dto;

/** A topic / tag inside the report period: how many answers it got and how many were wrong. */
public record VocabularyReportWeakTagDto(
        String tag,
        int attempts,
        int wrongAnswers,
        Integer accuracyPercent
) {
}