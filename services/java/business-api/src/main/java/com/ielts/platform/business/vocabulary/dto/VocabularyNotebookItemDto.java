package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * One merged notebook entry returned by {@code GET /api/v1/vocabulary/notebook}.
 *
 * <p>除了单词本身，还带完整解析字段：词性、英/美音标与发音、英文释义、常见搭配、一条例句（含中文翻译）、
 * CEFR 等级、主题与标签，让学员在生词本里点开一行就能看完一个词，不必再回背单词页翻一遍。
 *
 * <p>{@code favoritedAt}：收藏时间（ISO-8601，UTC）。生词本按「添加时间」排序需要它。
 *
 * <p>解析字段都可能为 {@code null}：词条没有的内容不编造，前端缺什么就不显示什么。
 */
public record VocabularyNotebookItemDto(
        String wordId,
        String word,
        String phonetic,
        String meaningZh,
        String meaningEn,
        String collocation,
        String exampleSentence,
        String exampleTranslation,
        String partOfSpeech,
        String phoneticUk,
        String phoneticUs,
        String audioUkUrl,
        String audioUsUrl,
        String illustrationUrl,
        String cefr,
        String topic,
        String topicLabel,
        List<String> tags,
        String source,
        String lastReviewedAt,
        String favoritedAt,
        String mastery,
        String folderId,
        String folderName
) {
}
