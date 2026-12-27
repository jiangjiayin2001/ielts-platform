package com.ielts.platform.business.admin.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/** Request body of {@code POST /api/v1/admin/vocabulary/import}. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record ImportVocabularyRequest(List<CreateVocabularyWordRequest> words) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
