package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One whole-paper practice session of the learner, used to aggregate per-skill progress on
 * {@code GET /api/v1/papers}. {@code gradableCount} is the number of answer rows with
 * {@code is_correct IS NOT NULL} and feeds both the percentage and the band estimate.
 */
public record PaperSessionProgressRow(
        UUID sessionId,
        UUID paperId,
        String skill,
        PracticeSessionStatus status,
        int totalQuestions,
        Integer correctCount,
        int gradableCount,
        Instant startedAt,
        Instant submittedAt
) {
}
