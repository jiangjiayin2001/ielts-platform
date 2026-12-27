package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** Projection of {@code vocab_word_tags} joined with the tag name, used for batch chip rendering. */
public record VocabularyWordTagRow(UUID wordId, String name) {
}
