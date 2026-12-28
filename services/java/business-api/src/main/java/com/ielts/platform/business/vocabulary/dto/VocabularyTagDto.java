package com.ielts.platform.business.vocabulary.dto;

/** A vocabulary tag (标签) shared by every word book. */
public record VocabularyTagDto(String tagId, String name, int wordCount) {
}
