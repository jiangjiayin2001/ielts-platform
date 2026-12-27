package com.ielts.platform.business.vocabulary.dto;

import com.fasterxml.jackson.annotation.JsonAnySetter;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

/**
 * 一本词书的学习计划请求体。
 *
 * <p>用于 {@code PUT /api/v1/vocabulary/books/{bookId}/plan}（完整计划）与
 * {@code PUT /api/v1/vocabulary/settings}（只有前两个字段的旧调用）。后三个字段是可选的，
 * 不传就沿用原有取值，保证老客户端不会因为新字段被清空。
 *
 * <ul>
 *   <li>{@code newPerDay} 每日新词上限，5–200；</li>
 *   <li>{@code reviewPerDay} 每日复习上限，20–1000（与 newPerDay 独立计数）；</li>
 *   <li>{@code targetRetention} 目标记忆保持率，0.8 / 0.85 / 0.9 / 0.95；</li>
 *   <li>{@code listenEnabled} / {@code spellingEnabled} 听音、拼写题型开关；</li>
 *   <li>{@code studyScope} 学习范围：ALL / UNLEARNED / FAVORITES。</li>
 * </ul>
 */
@JsonIgnoreProperties(ignoreUnknown = false)
public record VocabularySettingsRequest(
        Integer newPerDay,
        Double targetRetention,
        Integer reviewPerDay,
        Boolean listenEnabled,
        Boolean spellingEnabled,
        String studyScope
) {
    @JsonAnySetter
    public void rejectUnknown(String property, Object value) {
        throw new IllegalArgumentException("Unknown property.");
    }
}
