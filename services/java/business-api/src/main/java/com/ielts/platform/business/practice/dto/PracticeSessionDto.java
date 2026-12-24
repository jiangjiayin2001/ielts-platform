package com.ielts.platform.business.practice.dto;

/**
 * Session header returned to the learner. {@code correctCount}, {@code elapsedSeconds},
 * {@code submittedAt} and {@code scorePercent} are {@code null} until the attempt is submitted.
 */
public record PracticeSessionDto(
        String id,
        String questionSetId,
        String status,
        String startedAt,
        String submittedAt,
        Integer totalQuestions,
        Integer correctCount,
        Integer elapsedSeconds,
        Integer scorePercent
) {
}
