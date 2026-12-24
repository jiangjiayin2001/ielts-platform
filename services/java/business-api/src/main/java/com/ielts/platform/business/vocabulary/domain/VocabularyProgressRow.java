package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_progress}: the spaced-repetition state of one word for one learner. */
public record VocabularyProgressRow(
        UUID id,
        UUID userId,
        UUID wordId,
        int stage,
        Instant nextReviewAt,
        int correctCount,
        int wrongCount,
        String lastResult,
        Instant createdAt,
        Instant updatedAt
) {
}
