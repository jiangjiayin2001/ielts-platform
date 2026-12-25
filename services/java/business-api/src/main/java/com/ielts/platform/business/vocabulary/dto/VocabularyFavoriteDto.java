package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code POST /api/v1/vocabulary/favorites}. */
public record VocabularyFavoriteDto(
        String id,
        String wordId,
        String note,
        String createdAt
) {
}
