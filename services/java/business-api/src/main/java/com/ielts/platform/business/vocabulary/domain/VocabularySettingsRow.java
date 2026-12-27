package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * One row of {@code vocab_settings}: the learning plan of one learner for one word book.
 *
 * <p>A row existing means the learner has <em>selected</em> this book. Several books may be
 * selected at once (multi-book study); exactly one of them is {@code active}, which only decides
 * the default scope of statistics and reports — it does not gate studying.
 *
 * <p>Each book carries two independent daily quotas ({@code newPerDay} / {@code reviewPerDay}),
 * a target retention, the answer-mode toggles and a study scope. Independent quotas follow Anki's
 * model ({@code new_per_day} and {@code reviews_per_day} are separate counters) and the reference
 * vocab app's {@code daily_new_limit} / {@code daily_review_limit}.
 */
public record VocabularySettingsRow(
        UUID userId,
        UUID bookId,
        int newPerDay,
        int reviewPerDay,
        double targetRetention,
        boolean listenEnabled,
        boolean spellingEnabled,
        String studyScope,
        boolean active,
        Instant selectedAt,
        Instant createdAt,
        Instant updatedAt
) {
    /** 学习范围：整本书 / 只学未学过的词 / 只学自己收藏的词。 */
    public static final String SCOPE_ALL = "ALL";
    public static final String SCOPE_UNLEARNED = "UNLEARNED";
    public static final String SCOPE_FAVORITES = "FAVORITES";

    public static final int DEFAULT_NEW_PER_DAY = 15;
    public static final int DEFAULT_REVIEW_PER_DAY = 200;
    public static final double DEFAULT_TARGET_RETENTION = 0.9;
    public static final boolean DEFAULT_LISTEN_ENABLED = true;
    public static final boolean DEFAULT_SPELLING_ENABLED = true;
    public static final String DEFAULT_STUDY_SCOPE = SCOPE_ALL;
}
