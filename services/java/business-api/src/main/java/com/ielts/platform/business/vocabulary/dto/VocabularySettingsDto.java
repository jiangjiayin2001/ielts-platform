package com.ielts.platform.business.vocabulary.dto;

/** Data payload of {@code GET/PUT /api/v1/vocabulary/settings}. */
public record VocabularySettingsDto(
        int newPerDay,
        double targetRetention
) {
}
