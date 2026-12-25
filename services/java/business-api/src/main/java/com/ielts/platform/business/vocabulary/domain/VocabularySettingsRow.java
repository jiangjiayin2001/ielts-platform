package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** One row of {@code vocab_settings}: per-learner daily new quota and target retention. */
public record VocabularySettingsRow(
        UUID userId,
        int newPerDay,
        double targetRetention,
        Instant createdAt,
        Instant updatedAt
) {
    public static final int DEFAULT_NEW_PER_DAY = 15;
    public static final double DEFAULT_TARGET_RETENTION = 0.9;
}
