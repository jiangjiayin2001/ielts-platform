package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * Data payload of {@code GET /api/v1/vocabulary/study/queue}.
 *
 * <p>{@code source} 说明这批卡是哪一种任务：{@code MIXED}（到期复习 + 新词）、{@code REVIEW}
 * （只复习）、{@code NEW}（只学新词）。两个配额各自独立计数，复习不会挤占新词额度。
 */
public record VocabularyQueueDataDto(
        String source,
        int dueCount,
        int newCount,
        int dailyNewLimit,
        int dailyReviewLimit,
        int newDoneToday,
        int reviewDoneToday,
        List<VocabularyStudyItemDto> items
) {
}
