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
        java.util.List<String> tagNames,
        /** 词书 id 列表；省略或 null 表示不改归属，传空数组表示移出全部词书。 */
        java.util.List<String> bookIds
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
