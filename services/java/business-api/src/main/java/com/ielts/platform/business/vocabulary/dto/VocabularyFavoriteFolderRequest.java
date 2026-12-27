package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/** 把收藏词移动到某个分类；{@code folderId} 为 null 表示移回未分类。 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyFavoriteFolderRequest(String folderId) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}