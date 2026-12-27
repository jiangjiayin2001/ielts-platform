package com.ielts.platform.business.writing.dto;

import java.math.BigDecimal;

/** Per-criterion delta between the previous and the current version. */
public record WritingComparisonCriterionDeltaDto(
        String criterion,
        BigDecimal from,
        BigDecimal to
) {
}
