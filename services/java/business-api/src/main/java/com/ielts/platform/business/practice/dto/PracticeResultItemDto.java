package com.ielts.platform.business.practice.dto;

/**
 * One graded or pending result item.
 *
 * <p>{@code gradable} is {@code false} for {@code ESSAY} / {@code SPEAKING_PROMPT}: such items
 * carry {@code correct = null} and {@code correctAnswer = null} and are shown as pending review.
 * For gradable items {@code correct} is {@code true} or {@code false}.
 */
public record PracticeResultItemDto(
        String questionId,
        int seq,
        String prompt,
        String givenAnswer,
        String correctAnswer,
        Boolean correct,
        boolean gradable,
        String explanation
) {
}
