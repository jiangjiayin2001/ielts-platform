package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * Data payload of {@code GET /api/v1/vocabulary/study/review/queue}：每日复习队列。
 *
 * @param learnedCount 学过的词总量（有 FSRS 复习记录），用来告诉学员「可复习池」有多大
 * @param dueCount     今天到期需要复习的词数
 * @param items        本轮抽到的复习词，今天到期的排前面，其余按当天种子打散
 */
public record VocabularyReviewQueueDataDto(
        int learnedCount,
        int dueCount,
        List<VocabularyStudyItemDto> items
) {
}
