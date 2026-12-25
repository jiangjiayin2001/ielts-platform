package com.ielts.platform.business.vocabulary.dto;

/** One merged notebook entry returned by {@code GET /api/v1/vocabulary/notebook}. */
public record VocabularyNotebookItemDto(
        String wordId,
        String word,
        String phonetic,
        String meaningZh,
        String source,
        int stage,
        String lastReviewedAt,
        String mastery,
        String folderId,
        String folderName
) {
}