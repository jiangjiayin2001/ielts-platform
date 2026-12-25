package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_reviews}: FSRS memory state of one word for one learner. */
public record VocabularyReviewRow(
        UUID id,
        UUID userId,
        UUID wordId,
        String state,
        double stability,
        double difficulty,
        int reps,
        int lapses,
        Instant lastReviewAt,
        Instant dueAt,
        Instant createdAt,
        Instant updatedAt
) {
}
