package com.ielts.platform.business.writing.dto;

/**
 * Response of {@code GET /api/v1/writing/reviews/{id}/comparison}. When the previous version is
 * missing or not completed yet, {@code previous} (and therefore {@code deltas}) is null.
 */
public record WritingComparisonDto(
        WritingComparisonSideDto current,
        WritingComparisonSideDto previous,
        WritingComparisonDeltaDto deltas
) {
}
