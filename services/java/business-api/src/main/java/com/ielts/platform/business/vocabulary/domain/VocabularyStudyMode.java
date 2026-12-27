package com.ielts.platform.business.vocabulary.domain;

import java.util.Locale;

/** Active-recall study mode submitted together with a rating. */
public enum VocabularyStudyMode {
    MEANING_CHOICE,
    LISTEN_CHOICE,
    SPELLING,
    FLASHCARD,
    /** 语境填词：给例句挖空，让学员根据语境和中文释义把单词拼出来（P1）。 */
    CLOZE;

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
