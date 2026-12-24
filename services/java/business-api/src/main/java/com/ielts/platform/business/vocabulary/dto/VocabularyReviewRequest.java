package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code POST /api/v1/vocabulary/{wordId}/review}. The result arrives as a string
 * so invalid values are reported as the shared 400 VALIDATION_ERROR with a field detail.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyReviewRequest(String result) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
