package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/today}. */
public record VocabularyTodayDataDto(
        List<VocabularyItemDto> items,
        int dueCount,
        int newCount,
        int learnedCount
) {
}
