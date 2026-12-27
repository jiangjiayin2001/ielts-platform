package com.ielts.platform.business.vocabulary.domain;

/** Aggregated answer counters of one time window ({@code vocab_answer_logs}). */
public record VocabularyAnswerStatsRow(
        int attempts,
        int correctAnswers
) {
}