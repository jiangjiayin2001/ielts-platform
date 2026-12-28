package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_favorites}: a learner's favorite word with an optional note. */
public record VocabularyFavoriteRow(
        UUID id,
        UUID userId,
        UUID wordId,
        String note,
        Instant createdAt
) {
}
