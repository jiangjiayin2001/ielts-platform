package com.ielts.platform.business.admin.vocabulary.dto;

import com.ielts.platform.business.admin.dto.PageMetaDto;

import java.util.List;

/** Data payload of {@code GET /api/v1/admin/vocabulary}. */
public record AdminVocabularyListDataDto(
        List<AdminVocabularyWordDto> items,
        PageMetaDto page
) {
}
