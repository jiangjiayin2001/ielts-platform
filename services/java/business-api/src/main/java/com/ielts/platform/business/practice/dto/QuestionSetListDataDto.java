package com.ielts.platform.business.practice.dto;

import java.util.List;

/** {@code data} payload of {@code GET /api/v1/practice/question-sets}. */
public record QuestionSetListDataDto(List<QuestionSetSummaryDto> items) {
}
