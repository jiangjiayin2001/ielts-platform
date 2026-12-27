package com.ielts.platform.business.writing.dto;

import java.math.BigDecimal;
import java.util.List;

/** Delta block of the comparison: overall score, word count and the four criteria. */
public record WritingComparisonDeltaDto(
        BigDecimal overall,
        int wordCount,
        List<WritingComparisonCriterionDeltaDto> criteria
) {

    public WritingComparisonDeltaDto {
        criteria = criteria == null ? List.of() : List.copyOf(criteria);
    }
}
