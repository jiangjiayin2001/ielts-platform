package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One submitted attempt joined with its question-set title for practice history.
 * {@code questionSetTitle} carries the placeholder string when the set is missing or untitled;
 * {@code correctCount} / {@code elapsedSeconds} / {@code submittedAt} mirror the nullable columns.
 */
public record PracticeHistoryRow(
        UUID sessionId,
        String questionSetTitle,
        Instant submittedAt,
        int totalQuestions,
        Integer correctCount,
        Integer elapsedSeconds
) {
}
