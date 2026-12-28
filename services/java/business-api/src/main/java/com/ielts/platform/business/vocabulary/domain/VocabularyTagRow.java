package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** One row of {@code vocab_tags} with the number of words that carry it. */
public record VocabularyTagRow(UUID id, String name, int wordCount) {
}
