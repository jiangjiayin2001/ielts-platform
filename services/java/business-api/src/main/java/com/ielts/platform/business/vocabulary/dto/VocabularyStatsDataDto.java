package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/** Data payload of {@code GET /api/v1/vocabulary/stats}. */
public record VocabularyStatsDataDto(
        int totalWords,
        int learned,
        int mastered,
        int dueToday,
        int newToday,
        int streakDays,
        double targetRetention,
        int newPerDay,
        VocabularyStateCountsDto byState,
        List<VocabularyTopicStatDto> byTopic,
        List<VocabularyHeatmapDto> heatmap
) {
}
