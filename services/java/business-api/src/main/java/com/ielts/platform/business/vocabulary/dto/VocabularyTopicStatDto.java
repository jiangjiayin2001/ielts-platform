package com.ielts.platform.business.vocabulary.dto;

/** Word total and mastered count of one topic. */
public record VocabularyTopicStatDto(
        String topic,
        String label,
        int total,
        int mastered
) {
}
