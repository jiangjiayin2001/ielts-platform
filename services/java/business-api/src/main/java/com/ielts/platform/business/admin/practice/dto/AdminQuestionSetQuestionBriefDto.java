package com.ielts.platform.business.admin.practice.dto;

/** One read-only question brief of {@code GET /api/v1/admin/question-sets/{id}}. */
public record AdminQuestionSetQuestionBriefDto(
        int number,
        String type,
        String typeLabel,
        String promptExcerpt
) {
}
