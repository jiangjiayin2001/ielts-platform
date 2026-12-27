package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One answered card stored in {@code vocab_answer_logs} (drives weekly / monthly reports). */
public record VocabularyAnswerLogRow(
        UUID id,
        UUID userId,
        UUID wordId,
        String mode,
        String rating,
        boolean correct,
        Integer elapsedMs,
        Instant answeredAt
) {
}