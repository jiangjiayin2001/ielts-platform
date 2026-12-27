package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * One card of the daily study queue.
 *
 * <p>{@code favorited} 让卡片直接显示「已收藏」，省掉一次单独的收藏查询。
 */
public record VocabularyStudyItemDto(
        String wordId,
        String word,
        String phoneticUk,
        String phoneticUs,
        String partOfSpeech,
        String meaningCn,
        String meaningEn,
        String exampleSentence,
        String exampleTranslation,
        String topic,
        String topicLabel,
        String cefr,
        String collocation,
        String illustrationUrl,
        String audioUkUrl,
        String audioUsUrl,
        boolean isNew,
        String dueAt,
        List<VocabularyDistractorDto> distractors,
        boolean favorited,
        List<String> tags
) {
}