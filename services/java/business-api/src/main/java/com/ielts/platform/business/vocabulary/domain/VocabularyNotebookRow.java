package com.ielts.platform.business.vocabulary.domain;

import java.time.Instant;
import java.util.UUID;

/**
 * Projection of one notebook entry. 生词本只收收藏的词，{@code source} 目前恒为 {@code FAVORITE}
 * （保留字段是为了兼容老版本前端与历史数据）。
 *
 * <p>{@code meaningEn} / {@code collocation} / {@code exampleSentence} /
 * {@code exampleTranslation} 是词条自带的用法信息，可为 {@code null}（部分词没有例句或搭配）。
 *
 * <p>{@code folderId} / {@code folderName} 只在已归类时才有值，未归类为 {@code null}。
 *
 * <p>{@code favoritedAt} 是收藏时间，前端的「按添加时间排序」用它，不拿复习时间凑数。
 */
public record VocabularyNotebookRow(
        UUID wordId,
        String word,
        String phonetic,
        String meaningZh,
        String meaningEn,
        String collocation,
        String exampleSentence,
        String exampleTranslation,
        String source,
        int stage,
        Instant lastReviewedAt,
        Instant favoritedAt,
        String state,
        Double stability,
        UUID folderId,
        String folderName
) {
}
