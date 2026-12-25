package com.ielts.platform.business.vocabulary.dto;

/** One selectable word book (词书). */
public record VocabularyBookDto(
        String bookId,
        String name,
        String description,
        String level,
        int wordCount,
        boolean selected
) {
}
