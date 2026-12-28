package com.ielts.platform.business.practice.dto;

/** One row of {@code GET /api/v1/practice/history} and the admin student history endpoint. */
public record PracticeHistoryItemDto(
        String sessionId,
        String questionSetTitle,
        String skill,
        String submittedAt,
        int totalQuestions,
        Integer correctCount,
        Integer scorePercent,
        Integer elapsedSeconds
) {
}
