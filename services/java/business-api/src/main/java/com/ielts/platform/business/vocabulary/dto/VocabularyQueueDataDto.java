package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/study/queue}. */
public record VocabularyQueueDataDto(
        int dueCount,
        int newCount,
        int dailyNewLimit,
        List<VocabularyStudyItemDto> items
) {
}
