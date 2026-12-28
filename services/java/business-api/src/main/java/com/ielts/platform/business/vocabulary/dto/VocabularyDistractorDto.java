package com.ielts.platform.business.vocabulary.dto;

/** One wrong-word option of a study card. */
public record VocabularyDistractorDto(
        String wordId,
        String word,
        String meaningCn
) {
}
