package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Projection of one merged notebook entry: a favorite word or a word last marked FORGOT.
 *
 * <p>{@code folderId} / {@code folderName} 只在「收藏」且已归类时才有值；标记为「忘了」的词
 * 不参与分类，始终算未分类。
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