package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * Words used for a mistake-book practice round. {@code clearedCount} is the number of mistake-book
 * words that were missed before and cleared after two consecutive correct answers.
 */
public record VocabularyMistakeQueueDataDto(
        int total,
        int clearedCount,
        List<VocabularyStudyItemDto> items
) {
}