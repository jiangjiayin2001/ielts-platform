package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * Mistake book payload: {@code total} is the number of active mistakes, {@code clearedCount}
 * counts words that were missed before and have since been answered correctly twice in a row.
 */
public record VocabularyMistakeListDataDto(
        List<VocabularyMistakeItemDto> items,
        int total,
        int clearedCount
) {
}