package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code GET/PUT /api/v1/vocabulary/settings} and the per-book plan endpoints. */
public record VocabularySettingsDto(
        String bookId,
        int newPerDay,
        int reviewPerDay,
        double targetRetention,
        boolean listenEnabled,
        boolean spellingEnabled,
        String studyScope
) {
}
