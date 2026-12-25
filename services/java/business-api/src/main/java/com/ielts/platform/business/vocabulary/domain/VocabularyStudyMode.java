package com.ielts.platform.business.vocabulary.domain;

import java.util.Locale;

/** Active-recall study mode submitted together with a rating. */
public enum VocabularyStudyMode {
    MEANING_CHOICE,
    LISTEN_CHOICE,
    SPELLING,
    FLASHCARD;

    public static VocabularyStudyMode fromCode(String code) {
        if (code == null || code.isBlank()) {
            return null;
        }
        try {
            return VocabularyStudyMode.valueOf(code.strip().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }
}
