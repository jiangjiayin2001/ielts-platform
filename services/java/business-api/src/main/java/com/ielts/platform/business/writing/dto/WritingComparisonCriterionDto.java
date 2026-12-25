package com.ielts.platform.business.writing.dto;

import java.math.BigDecimal;

/** One criterion row of a comparison side (current or previous version). */
public record WritingComparisonCriterionDto(
        String criterion,
        String label,
        BigDecimal estimate
) {
}
