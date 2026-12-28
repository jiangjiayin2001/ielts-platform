package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * 词书模块的入口状态，供词汇首页决定「能不能直接开始学习」。
 *
 * <p>{@code state} 取值：
 * <ul>
 *   <li>{@code NO_BOOK} —— 一本词书都没选，必须先去词书选择页；</li>
 *   <li>{@code BOOK_EMPTY} —— 选了词书但书里没有单词，提示换书；</li>
 *   <li>{@code READY} —— 有可学任务（新词或到期复习）；</li>
 *   <li>{@code ALL_DONE} —— 已选词书全部学完且今天没有到期复习，显示完成态。</li>
 * </ul>
 *
 * <p>{@code availableNew} / {@code availableReview} 是「今天还能学几个」，已扣掉今天用掉的
 * 配额；{@code mistakes} 是错词本里待强化的词数（不计入每日配额，单独入口）。
 */
public record VocabularyEntryDataDto(
        String state,
        List<String> selectedBookIds,
        String activeBookId,
        String activeBookName,
        PlanSummary plan,
        Available available,
        Totals totals
) {
    public record PlanSummary(int newPerDay, int newDone, int reviewPerDay, int reviewDone,
                              double targetRetention, boolean listenEnabled,
                              boolean spellingEnabled, String studyScope) {
    }

    public record Available(int newWords, int dueReviews, int mistakes, int masteredDue) {
    }

    public record Totals(int totalWords, int learned, int mastered, int dueToday) {
    }
}
