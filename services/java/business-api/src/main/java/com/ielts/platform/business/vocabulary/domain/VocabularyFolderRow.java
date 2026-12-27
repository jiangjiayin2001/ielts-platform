package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/** 一个学员自建的词汇分类（生词本分组）。 */
public record VocabularyFolderRow(
        UUID id,
        UUID userId,
        String name,
        int sortOrder,
        Instant createdAt
) {
}
