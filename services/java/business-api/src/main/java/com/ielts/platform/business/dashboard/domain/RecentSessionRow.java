package com.ielts.platform.business.dashboard.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One submitted session row of {@code GET /api/v1/dashboard}'s recent list (latest five).
 * {@code paperId} is null for 题型精练 sessions, {@code questionSetId} is null for whole papers.
 */
public record RecentSessionRow(
        UUID sessionId,
        String title,
        String skill,
        Instant submittedAt,
        int totalQuestions,
        int gradableCount,
        Integer correctCount,
        String paperId,
        String questionSetId
) {
}
