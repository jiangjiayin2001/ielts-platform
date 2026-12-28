package com.ielts.platform.business.vocabulary.dto;

/** A word the learner got wrong most often inside a report period. */
public record VocabularyMistakeBriefDto(
        String wordId,
        String word,
        String meaningZh,
        int wrongCount
) {
}