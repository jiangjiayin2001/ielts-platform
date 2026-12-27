package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One learner attempt row. {@code correctCount} / {@code elapsedSeconds} / {@code submittedAt} are
 * {@code null} while the attempt is {@link PracticeSessionStatus#IN_PROGRESS}.
 *
 * <p>A legacy attempt belongs to one question set ({@code questionSetId} non-null, paper fields
 * null). A V15 whole-paper attempt has {@code questionSetId == null} and carries {@code paperId},
 * {@code skill} and {@code timeLimitSeconds} instead.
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
        Instant submittedAt,
        UUID paperId,
        String skill,
        Integer timeLimitSeconds
) {

    /** Legacy constructor used by standalone question-set attempts. */
    public PracticeSessionRow(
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
        this(id, userId, questionSetId, status, totalQuestions, correctCount, elapsedSeconds,
                startedAt, submittedAt, null, null, null);
    }
}
