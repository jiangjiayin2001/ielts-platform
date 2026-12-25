package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** Projection of one merged notebook entry: a favorite word or a word last marked FORGOT. */
public record VocabularyNotebookRow(
        UUID wordId,
        String word,
        String phonetic,
        String meaningZh,
        String source,
        int stage,
        Instant lastReviewedAt,
        String state,
        Double stability
) {
}
