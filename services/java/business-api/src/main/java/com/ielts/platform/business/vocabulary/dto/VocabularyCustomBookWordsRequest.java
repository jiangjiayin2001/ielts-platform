package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

/**
 * 学员自建词书的加词请求体：{@code POST /api/v1/vocabulary/custom-books/{bookId}/words}。
 *
 * <p>{@code wordIds} 一次最多 200 个；不存在的词会被静默剔除（返回目录里 {@code totalWords}
 * 即为真实结果），全部无效时报 {@code VOCABULARY_CUSTOM_BOOK_INVALID}。
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyCustomBookWordsRequest(
        List<String> wordIds
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
