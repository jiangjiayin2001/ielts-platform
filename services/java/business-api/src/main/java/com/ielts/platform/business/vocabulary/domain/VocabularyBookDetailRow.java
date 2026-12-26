package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Administrator view of one {@code vocab_books} row: every persisted column plus the number of
 * words currently linked to it. Learner-facing book lists use the lighter
 * {@link VocabularyBookRow}; this row is never hard-coded, it mirrors the table.
 */
public record VocabularyBookDetailRow(
        UUID id,
        String slug,
        String name,
        String description,
        String examType,
        String level,
        String source,
        int sortOrder,
        boolean builtIn,
        int wordCount,
        Instant createdAt,
        Instant updatedAt
) {
}