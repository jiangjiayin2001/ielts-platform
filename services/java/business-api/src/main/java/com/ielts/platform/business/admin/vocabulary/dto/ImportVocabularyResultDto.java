package com.ielts.platform.business.admin.vocabulary.dto;

/** Data payload of {@code POST /api/v1/admin/vocabulary/import}: newly inserted and skipped counts. */
public record ImportVocabularyResultDto(int imported, int skipped) {
}
