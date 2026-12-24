package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One learner attempt row. {@code correctCount} / {@code elapsedSeconds} / {@code submittedAt} are
 * {@code null} while the attempt is {@link PracticeSessionStatus#IN_PROGRESS}.
 */
public record PracticeSessionRow(
        UUID id,
        UUID userId,
        UUID questionSetId,
        PracticeSessionStatus status,
        int totalQuestions,
        Integer correctCount,
        Integer elapsedSeconds,
        Instant startedAt,
        Instant submittedAt
) {
}
