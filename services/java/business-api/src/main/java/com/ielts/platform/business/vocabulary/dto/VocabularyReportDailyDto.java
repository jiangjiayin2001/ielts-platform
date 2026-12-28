package com.ielts.platform.business.vocabulary.dto;

/** One calendar day of the weekly / monthly report (learner local timezone). */
public record VocabularyReportDailyDto(
        String date,
        int newWords,
        int answers,
        int correctAnswers
) {
}