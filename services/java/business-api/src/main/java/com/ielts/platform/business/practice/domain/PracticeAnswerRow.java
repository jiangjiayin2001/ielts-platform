package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One answer row written once per question per session
 * (V12 unique key {@code uk_practice_answers_session_question}).
 *
 * <p>{@code correct} is {@code null} for non-graded question types ({@code ESSAY},
 * {@code SPEAKING_PROMPT}): the DB column is nullable since V14 and NULL means "pending review",
 * never "wrong".
 */
public record PracticeAnswerRow(
        UUID id,
        UUID sessionId,
        UUID questionId,
        String answerJson,
        Boolean correct,
        Instant createdAt
) {
}
