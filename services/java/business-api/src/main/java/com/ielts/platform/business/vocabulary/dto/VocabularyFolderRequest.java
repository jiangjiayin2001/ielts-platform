package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 新建 / 重命名生词本分类的请求体。名字由服务层裁剪首尾空格后校验长度，
 * 这样前端不会因为多敲一个空格被判为空。
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyFolderRequest(String name) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}