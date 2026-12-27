package com.ielts.platform.business.vocabulary.dto;

/** A word answered wrong most often inside the report period. */
public record VocabularyReportTopWordDto(
        String wordId,
        String word,
        String meaningZh,
        int wrongCount
) {
}