package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** Projection of one favorite row joined with its vocabulary word for the favorites list. */
public record VocabularyFavoriteItemRow(
        UUID wordId,
        String word,
        String phonetic,
        String meaningZh,
        String meaningEn,
        String note,
        Instant createdAt
) {
}
