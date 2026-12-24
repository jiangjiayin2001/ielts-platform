package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/** {@code data} object of {@code GET /api/v1/admin/practice/question-sets}. */
public record AdminQuestionSetListDataDto(
        List<AdminQuestionSetSummaryDto> items
) {
}
