package com.ielts.platform.business.vocabulary.dto;

import java.util.List;

/**
 * Weekly / monthly learning report ({@code GET /api/v1/vocabulary/report}).
 *
 * <p>{@code startDate} / {@code endDate} are inclusive local calendar dates (ISO yyyy-MM-dd);
 * {@code offset} is how many periods back the report points (0 = current week / month).
 */
public record VocabularyReportDataDto(
        String period,
        int offset,
        String startDate,
        String endDate,
        VocabularyReportTotalsDto totals,
        VocabularyReportPreviousDto previous,
        List<VocabularyReportDailyDto> daily,
        List<VocabularyReportWeakTagDto> weakTags,
        List<VocabularyReportTopWordDto> topWords
) {
}