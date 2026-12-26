package com.ielts.platform.business.vocabulary.dto;

/**
 * One merged notebook entry returned by {@code GET /api/v1/vocabulary/notebook}.
 *
 * <p>除了单词本身，还带英文释义、常见搭配和一条例句（含中文翻译），
 * 让学员在生词本里就能看到「怎么用」，不必再回背单词页翻一遍。
 *
 * <p>{@code favoritedAt}：收藏时间（ISO-8601，UTC）。生词本按「添加时间」排序需要它。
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
        String source,
        int stage,
        String lastReviewedAt,
        String favoritedAt,
        String mastery,
        String folderId,
        String folderName
) {
}
