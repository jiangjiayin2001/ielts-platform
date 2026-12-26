package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * 一次学习任务：明确告诉前端这批卡从哪来，不允许把新词、到期复习、错词强化、已掌握复习
 * 混成一条随机队列。
 *
 * <p>{@code source} 取值 {@code NEW} / {@code REVIEW} / {@code MISTAKE} / {@code MASTERED}
 * / {@code MIXED}（MIXED = NEW + REVIEW，各自按自己的配额生成）。
 * {@code quotas} 返回本次使用的上限与今天已用掉的数量，便于前端显示「今天新词 8/20」。
 */
public record VocabularyTasksDataDto(
        String source,
        int dueCount,
        int newCount,
        int againCount,
        Quotas quotas,
        List<VocabularyStudyItemDto> items
) {
    public record Quotas(int newPerDay, int newDone, int reviewPerDay, int reviewDone) {
    }
}
