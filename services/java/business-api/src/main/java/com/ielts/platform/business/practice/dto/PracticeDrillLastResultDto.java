package com.ielts.platform.business.practice.dto;

/**
 * Summary of the learner's most recent SUBMITTED attempt on a drill. {@code total} is the total
 * question count of that attempt; {@code percent} uses gradable questions as the denominator and
 * is null when the attempt has no auto-gradable question.
 */
public record PracticeDrillLastResultDto(
        int correct,
        int total,
        Integer percent,
        String submittedAt,
        String sessionId
) {
}
