package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/**
 * One row of {@code vocab_books} with its word count.
 *
 * <p>{@code examType} 是「适用考试」（本产品目前只有 IELTS），{@code level} 是难度区间
 * （A1-A2 / B1-B2 / C1-C2），{@code ownerUserId} 非空表示学员自建词书。
 */
public record VocabularyBookRow(
        UUID id,
        String name,
        String description,
        String level,
        String examType,
        UUID ownerUserId,
        boolean builtIn,
        int wordCount
) {
}
