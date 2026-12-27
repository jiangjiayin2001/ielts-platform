package com.ielts.platform.business.practice.dto;

/**
 * Score header of a submitted attempt. {@code scorePercent} is rounded to the nearest integer and
 * uses the number of gradable questions as its denominator; it is {@code null} when the set has no
 * auto-gradable question (e.g. a writing-only attempt), never a division by zero.
 */
public record PracticeResultDto(
        String sessionId,
        String status,
        String submittedAt,
        int totalQuestions,
        int correctCount,
        Integer scorePercent,
        Integer elapsedSeconds
) {
}
