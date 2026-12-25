package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of {@code vocab_settings}: the learning plan of one learner for one word book.
 *
 * <p>A learner may add several books; each added book carries its own daily new quota and
 * target retention, and exactly one book per learner is {@code active} (the one being studied).
 */
public record VocabularySettingsRow(
        UUID userId,
        UUID bookId,
        int newPerDay,
        double targetRetention,
        boolean active,
        Instant createdAt,
        Instant updatedAt
) {
    public static final int DEFAULT_NEW_PER_DAY = 15;
    public static final double DEFAULT_TARGET_RETENTION = 0.9;
}
