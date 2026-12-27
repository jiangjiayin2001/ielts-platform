package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code POST /api/v1/vocabulary/favorites}. The wordId arrives as a string so a
 * malformed value is reported as the shared 400 VALIDATION_ERROR with a field detail.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyFavoriteRequest(String wordId, String note) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
