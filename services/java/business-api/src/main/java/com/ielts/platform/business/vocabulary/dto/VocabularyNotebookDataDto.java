package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/notebook}. */
public record VocabularyNotebookDataDto(
        List<VocabularyNotebookItemDto> items,
        int total
) {
}
