package com.ielts.platform.business.vocabulary.dto;

/** Totals of one report period. {@code accuracyPercent} is {@code null} when no answer exists. */
public record VocabularyReportTotalsDto(
        int newWords,
        int answers,
        int correctAnswers,
        Integer accuracyPercent,
        int studyDays,
        int learnedNow,
        int masteredNow,
        int streakDays
) {
}