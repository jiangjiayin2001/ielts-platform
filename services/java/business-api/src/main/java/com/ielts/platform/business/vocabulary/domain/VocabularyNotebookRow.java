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
 * <p>{@code partOfSpeech} / {@code phoneticUk} / {@code phoneticUs} / {@code audioUkUrl} /
 * {@code audioUsUrl} / {@code cefr} / {@code topic} / {@code tags} 是词条自身的解析字段，
 * 生词本展开行直接展示这些真实值；缺什么就是 {@code null}，后端不编造派生词或词根。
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
        String partOfSpeech,
        String phoneticUk,
        String phoneticUs,
        String audioUkUrl,
        String audioUsUrl,
        String illustrationUrl,
        String cefr,
        String topic,
        String tags,
        String source,
        Instant lastReviewedAt,
        Instant favoritedAt,
        String state,
        Double stability,
        UUID folderId,
        String folderName
) {
}
