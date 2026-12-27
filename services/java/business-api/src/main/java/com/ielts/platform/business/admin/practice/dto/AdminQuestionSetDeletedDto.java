package com.ielts.platform.business.admin.practice.dto;

/** {@code data} object of {@code DELETE /api/v1/admin/question-sets/{id}}. */
public record AdminQuestionSetDeletedDto(
        boolean deleted
) {
}
