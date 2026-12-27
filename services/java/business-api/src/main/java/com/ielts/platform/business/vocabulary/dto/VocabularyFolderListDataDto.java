package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** {@code GET /api/v1/vocabulary/folders} 的返回体。 */
public record VocabularyFolderListDataDto(
        List<VocabularyFolderDto> items,
        int total
) {
}