package com.ielts.platform.business.admin.vocabulary.dto;

/**
 * Administrator view of one word book. Every field is read from {@code vocab_books}; nothing
 * (source, built-in flag, word count) is synthesised in code.
 */
public record AdminBookDto(
        String bookId,
        String slug,
        String name,
        String description,
        String examType,
        String level,
        String source,
        int sortOrder,
        int wordCount,
        boolean builtIn,
        String createdAt,
        String updatedAt
) {
}