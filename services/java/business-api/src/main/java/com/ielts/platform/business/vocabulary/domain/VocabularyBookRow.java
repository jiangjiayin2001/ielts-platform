package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** One row of {@code vocab_books} with its word count. */
public record VocabularyBookRow(
        UUID id,
        String name,
        String description,
        String level,
        int wordCount
) {
}
