package com.ielts.platform.business.vocabulary.dto;

/** One word book (词书) with the learner's per-book study plan. */
public record VocabularyBookDto(
        String bookId,
        String name,
        String description,
        String level,
        int wordCount,
        boolean added,
        boolean active,
        Integer newPerDay,
        Double targetRetention
) {
}
