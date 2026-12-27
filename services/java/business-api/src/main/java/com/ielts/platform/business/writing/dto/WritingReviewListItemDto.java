package com.ielts.platform.business.writing.dto;

import com.ielts.platform.business.writing.domain.WritingReviewStatus;
import com.ielts.platform.business.writing.domain.WritingTaskType;

import java.math.BigDecimal;

/**
 * Lightweight list row of {@code GET /api/v1/writing/reviews}: no essay text and no full report,
 * only the overall estimate once the review is completed.
 */
public record WritingReviewListItemDto(
        String id,
        WritingReviewStatus status,
        WritingTaskType taskType,
        int wordCount,
        int version,
        String createdAt,
        BigDecimal overallEstimate
) {
}
