package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Projection of one notebook entry. 生词本只收收藏的词，{@code source} 目前恒为 {@code FAVORITE}
 * （保留字段是为了兼容老版本前端与历史数据）。
 *
 * <p>{@code folderId} / {@code folderName} 只在已归类时才有值，未归类为 {@code null}。
 */
public record VocabularyNotebookRow(
        UUID wordId,
        String word,
        String phonetic,
        String meaningZh,
        String source,
        int stage,
        Instant lastReviewedAt,
        String state,
        Double stability,
        UUID folderId,
        String folderName
) {
}