package com.ielts.platform.business.vocabulary.dto;

import com.ielts.platform.business.admin.dto.PageMetaDto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/library}. */
public record VocabularyLibraryDataDto(
        List<VocabularyLibraryItemDto> items,
        PageMetaDto page
) {
}
