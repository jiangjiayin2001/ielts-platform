package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One practice session of the learner on a standalone question set, used to aggregate the drill
 * list progress fields.
 *
 * <p>{@code gradableCount} counts answer rows of that session with {@code is_correct IS NOT NULL};
 * it is the denominator of the percentage and is zero for writing/speaking-only attempts.
 */
public record QuestionSetProgressRow(
        UUID sessionId,
        UUID questionSetId,
        PracticeSessionStatus status,
        int totalQuestions,
        Integer correctCount,
        int gradableCount,
        Instant startedAt,
        Instant submittedAt
) {
}
