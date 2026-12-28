package com.ielts.platform.business.writing.dto;

import com.ielts.platform.business.writing.domain.WritingReviewStatus;
import com.ielts.platform.business.writing.domain.WritingTaskType;

/**
 * Response of {@code GET /api/v1/writing/reviews/{id}}. {@code report} is present only when the
 * review is COMPLETED.
 */
public record WritingReviewStatusDataDto(
        String id,
        WritingReviewStatus status,
        WritingTaskType taskType,
        int wordCount,
        int version,
        String rootId,
        String createdAt,
        String completedAt,
        WritingReportDto report
) {
}
