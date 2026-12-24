package com.ielts.platform.business.practice.dto;

/** One row of {@code GET /api/v1/practice/question-sets}. */
public record QuestionSetSummaryDto(
        String id,
        String title,
        String skill,
        String level,
        int questionCount
) {
}
