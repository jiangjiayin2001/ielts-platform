package com.ielts.platform.business.admin.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** Request body of {@code POST /api/v1/admin/vocabulary}. */
@JsonIgnoreProperties(ignoreUnknown = false)
public record CreateVocabularyWordRequest(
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
        /** 词书 id 列表；可选，省略表示暂不放进任何词书，未知 id 会被拒绝。 */
        java.util.List<String> bookIds
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
