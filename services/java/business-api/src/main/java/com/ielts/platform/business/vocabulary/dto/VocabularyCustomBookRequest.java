package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 学员自建词书（T71）的建书 / 改书请求体：
 * {@code POST /api/v1/vocabulary/custom-books} 与
 * {@code PATCH /api/v1/vocabulary/custom-books/{bookId}}。
 *
 * <p>创建时 {@code name} 必填（1–40 字符）；{@code description}（≤200）、{@code level}（≤24）、
 * {@code examType}（默认 IELTS）可选。修改时语义与 {@link VocabularySettingsRequest} 一致：
 * 传 null 表示不改，传空串表示清空可空字段。{@code slug}、{@code ownerUserId}、{@code builtIn}
 * 全部由服务端决定，不接受客户端传入。
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularyCustomBookRequest(
        String name,
        String description,
        String level,
        String examType
) {

    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
