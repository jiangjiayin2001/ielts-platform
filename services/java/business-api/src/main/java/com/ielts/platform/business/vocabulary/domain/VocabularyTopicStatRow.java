package com.ielts.platform.business.vocabulary.domain;

/** Aggregated word total and mastered count for one topic. */
public record VocabularyTopicStatRow(String topic, int total, int mastered) {
}
