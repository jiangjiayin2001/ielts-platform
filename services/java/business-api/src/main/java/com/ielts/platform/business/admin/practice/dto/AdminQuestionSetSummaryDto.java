package com.ielts.platform.business.admin.practice.dto;

/** One row of {@code GET /api/v1/admin/practice/question-sets}. */
public record AdminQuestionSetSummaryDto(
        String id,
        String title,
        String skill,
        String level,
        int questionCount,
        String licenseStatus,
        String createdAt
) {
}
