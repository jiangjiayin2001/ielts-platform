package com.ielts.platform.business.writing.dto;

import java.math.BigDecimal;
import java.util.List;

/** One version snapshot inside the comparison response. */
public record WritingComparisonSideDto(
        int version,
        BigDecimal overallEstimate,
        int wordCount,
        List<WritingComparisonCriterionDto> criteria
) {

    public WritingComparisonSideDto {
        criteria = criteria == null ? List.of() : List.copyOf(criteria);
    }
}
