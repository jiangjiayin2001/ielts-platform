package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/favorites}. */
public record VocabularyFavoriteListDataDto(
        List<VocabularyFavoriteItemDto> items,
        int total
) {
}
