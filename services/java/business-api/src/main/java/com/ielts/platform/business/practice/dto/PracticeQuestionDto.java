package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * A question as shown to the learner <em>before</em> grading: the correct answer and the
 * explanation are never part of this DTO.
 *
 * <p>{@code minWords} (ESSAY), {@code part} and {@code bulletPoints} (SPEAKING_PROMPT) are {@code
 * null} / empty for other types. Listening audio is delivered on the question set (the session's
 * {@code questionSetId} resolves to a set summary carrying {@code audioUrl}), not per question.
 */
public record PracticeQuestionDto(
        String id,
        int seq,
        String type,
        String prompt,
        List<String> options,
        Integer minWords,
        String part,
        List<String> bulletPoints
) {
}
