package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** All word books plus the identifier of the one the learner is studying. */
public record VocabularyBookListDataDto(List<VocabularyBookDto> items, String selectedBookId) {
}
