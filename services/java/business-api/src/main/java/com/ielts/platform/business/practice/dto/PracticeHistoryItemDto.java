package com.ielts.platform.business.practice.dto;

/** One row of {@code GET /api/v1/practice/history}. */
public record PracticeHistoryItemDto(
        String sessionId,
        String questionSetTitle,
        String submittedAt,
        int totalQuestions,
        Integer correctCount,
        Integer scorePercent,
        Integer elapsedSeconds
) {
}
