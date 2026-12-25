package com.ielts.platform.business.writing.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Persistence row of {@code writing_reviews} (V21). All nullable columns are boxed so the mapper
 * can faithfully reproduce the database state.
 */
public record WritingReviewRow(
        UUID id,
        UUID userId,
        UUID sessionId,
        UUID questionId,
        WritingTaskType taskType,
        String promptText,
        String essayText,
        String essayHash,
        int wordCount,
        WritingReviewStatus status,
        int attemptCount,
        Instant nextAttemptAt,
        UUID rootId,
        int version,
        String reportJson,
        String errorMessage,
        String modelId,
        String rubricVersion,
        Instant createdAt,
        Instant updatedAt,
        Instant completedAt
) {
}
