package com.ielts.platform.business.vocabulary.domain;

import java.util.UUID;

/**
 * 一本词书的静态信息 + 该学员在这本书上的累计进度（一次查询取全）。
 *
 * <p>只放「不需要再算」的东西：书本身的字段和 learned / mastered / due 三个计数。
 * 今日配额消耗与计划参数由 service 层用 vocab_settings 和 {@code countBookDayProgress}
 * 补齐，避免一条 SQL 里塞三个子查询。
 */
public record VocabularyBookStatRow(
        UUID bookId,
        String name,
        String description,
        String level,
        String examType,
        boolean builtIn,
        UUID ownerUserId,
        int totalWords,
        int learned,
        int mastered,
        int due
) {
}
