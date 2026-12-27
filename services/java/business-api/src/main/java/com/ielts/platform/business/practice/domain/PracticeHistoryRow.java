package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One submitted attempt joined with its question-set title and skill for practice history.
 * {@code questionSetTitle} carries the placeholder string when the set is missing or untitled;
 * {@code skill} is null when the question set is no longer readable; {@code correctCount} /
 * {@code elapsedSeconds} / {@code submittedAt} mirror the nullable columns.
 * {@code gradableCount} counts the answers of this attempt that were graded (is_correct is not
 * null); it is the divisor of the percentage, and zero for writing / speaking only attempts.
 */
public record PracticeHistoryRow(
        UUID sessionId,
        String questionSetTitle,
        String skill,
        Instant submittedAt,
        int totalQuestions,
        int gradableCount,
        Integer correctCount,
        Integer elapsedSeconds
) {
}
