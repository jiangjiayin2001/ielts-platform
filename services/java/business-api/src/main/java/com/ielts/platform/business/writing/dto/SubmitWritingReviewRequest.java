package com.ielts.platform.business.writing.dto;

/**
 * Body of {@code POST /api/v1/writing/reviews}. {@code taskType} is kept as a raw string so the
 * service can map an invalid value to the shared 400 VALIDATION_ERROR with a field detail.
 */
public record SubmitWritingReviewRequest(
        String taskType,
        String promptText,
        String essayText,
        String sessionId,
        String questionId,
        String rootId
) {
}
