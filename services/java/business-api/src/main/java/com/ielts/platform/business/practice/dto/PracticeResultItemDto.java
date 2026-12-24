package com.ielts.platform.business.practice.dto;

/** Graded answer as returned by submit and by a re-read of a submitted session. */
public record PracticeResultItemDto(
        String questionId,
        int seq,
        String prompt,
        String givenAnswer,
        String correctAnswer,
        boolean correct,
        String explanation
) {
}
