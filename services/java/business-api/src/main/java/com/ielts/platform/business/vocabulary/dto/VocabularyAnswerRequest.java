package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code POST /api/v1/vocabulary/study/answer}. Rating and mode arrive as strings
 * so invalid values map to the dedicated 400 {@code VOCABULARY_RATING_INVALID} error.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyAnswerRequest(
        String wordId,
        String rating,
        String mode,
        Integer elapsedMs
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
