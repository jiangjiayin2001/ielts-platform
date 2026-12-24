package com.ielts.platform.business.practice.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One graded answer row. Written exactly once per question per session
 * (V12 unique key {@code uk_practice_answers_session_question}).
 */
public record PracticeAnswerRow(
        UUID id,
        UUID sessionId,
        UUID questionId,
        String answerJson,
        boolean correct,
        Instant createdAt
) {
}
