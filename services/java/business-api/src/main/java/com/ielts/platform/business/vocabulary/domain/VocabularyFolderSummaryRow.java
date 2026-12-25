package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** 分类列表里的一行：分类本身 + 该分类下的收藏词数量。 */
public record VocabularyFolderSummaryRow(
        UUID id,
        String name,
        int wordCount
) {
}
