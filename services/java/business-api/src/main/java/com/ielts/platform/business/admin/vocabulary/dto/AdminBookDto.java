package com.ielts.platform.business.admin.vocabulary.dto;

/** Administrator view of one word book. */
public record AdminBookDto(
        String bookId,
        String name,
        String description,
        String level,
        int wordCount,
        String source,
        boolean builtIn
) {
}
