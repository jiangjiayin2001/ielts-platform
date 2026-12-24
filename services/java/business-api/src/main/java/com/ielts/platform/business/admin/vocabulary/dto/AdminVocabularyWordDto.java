package com.ielts.platform.business.admin.vocabulary.dto;

/**
 * Administrator view of one vocabulary word. All nullable columns stay present in the JSON so
 * the contract can declare them required-and-nullable.
 */
public record AdminVocabularyWordDto(
        String wordId,
        String word,
        String phonetic,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String tags,
        String level,
        String createdAt,
        String updatedAt
) {
}
