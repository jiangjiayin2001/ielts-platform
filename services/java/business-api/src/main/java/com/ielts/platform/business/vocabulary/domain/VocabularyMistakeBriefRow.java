package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/** A word the learner got wrong most often inside a report period. */
public record VocabularyMistakeBriefRow(
        UUID wordId,
        String word,
        String meaningZh,
        int wrongCount
) {
}