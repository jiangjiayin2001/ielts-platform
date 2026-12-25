package com.ielts.platform.business.writing.dto;

import java.math.BigDecimal;

/** One of the four IELTS writing criteria in the structured report. */
public record WritingCriterionDto(
        String criterion,
        String label,
        BigDecimal estimate,
        String comment
) {
}
