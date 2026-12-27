package com.ielts.platform.business.vocabulary.dto;

/** Totals of the previous period (same length, directly before the current one). */
public record VocabularyReportPreviousDto(
        int newWords,
        int answers,
        int correctAnswers,
        Integer accuracyPercent
) {
}