package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** All word books plus the identifier of the book the learner is currently studying. */
public record VocabularyBookListDataDto(List<VocabularyBookDto> items, String activeBookId) {
}
