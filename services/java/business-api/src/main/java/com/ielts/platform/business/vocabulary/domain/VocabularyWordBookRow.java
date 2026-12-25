package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** One (word → book) link: which book a word belongs to, used by the admin word list. */
public record VocabularyWordBookRow(
        UUID wordId,
        UUID bookId,
        String name
) {
}