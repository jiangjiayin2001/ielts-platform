package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Request body of {@code PUT /api/v1/vocabulary/settings}. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularySettingsRequest(
        Integer newPerDay,
        Double targetRetention
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
