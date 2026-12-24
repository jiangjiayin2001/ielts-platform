package com.ielts.platform.business.practice.dto;

/** Score header of a submitted attempt. {@code scorePercent} is rounded to the nearest integer. */
public record PracticeResultDto(
        String sessionId,
        String status,
        String submittedAt,
        int totalQuestions,
        int correctCount,
        int scorePercent,
        Integer elapsedSeconds
) {
}
