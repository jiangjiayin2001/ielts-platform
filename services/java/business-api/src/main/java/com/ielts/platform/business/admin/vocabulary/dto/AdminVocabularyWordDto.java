package com.ielts.platform.business.admin.vocabulary.dto;

import java.util.List;

/**
 * Administrator view of one vocabulary word. All nullable columns stay present in the JSON so
 * the contract can declare them required-and-nullable.
 *
 * <p>{@code tagNames} 是 V31 起的动态标签（可多选）；{@code tags} 是早期逗号分隔的字符串，仅保留兼容。
 * {@code books} 是该词当前归属的词书（N:N，可在管理端编辑）。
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
        String updatedAt,
        List<String> tagNames,
        List<AdminWordBookRefDto> books
) {
}
