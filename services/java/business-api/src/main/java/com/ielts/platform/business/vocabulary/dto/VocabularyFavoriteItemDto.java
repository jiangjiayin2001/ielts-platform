package com.ielts.platform.business.vocabulary.dto;

/** One favorite entry returned by {@code GET /api/v1/vocabulary/favorites}. */
public record VocabularyFavoriteItemDto(
        String wordId,
        String word,
        String phonetic,
        String meaningZh,
        String meaningEn,
        String note,
        String createdAt
) {
}
