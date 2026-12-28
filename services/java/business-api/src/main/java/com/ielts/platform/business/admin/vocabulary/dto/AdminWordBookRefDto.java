package com.ielts.platform.business.admin.vocabulary.dto;

/** A book a word belongs to (id + display name), embedded in {@link AdminVocabularyWordDto}. */
public record AdminWordBookRefDto(
        String bookId,
        String name
) {
}