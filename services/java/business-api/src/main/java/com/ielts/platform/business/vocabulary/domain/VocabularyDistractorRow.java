package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** One distractor option (wrong word) for a "meaning to word" question. */
public record VocabularyDistractorRow(UUID wordId, String word, String meaningCn) {
}
