package com.ielts.platform.business.admin.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * Request body of {@code PATCH /api/v1/admin/vocabulary/{wordId}}. Absent or null fields keep
 * their stored value; blank optional strings clear the column.
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record UpdateVocabularyWordRequest(
        String word,
        String phonetic,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String tags,
        String level,
        java.util.List<String> tagNames
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
