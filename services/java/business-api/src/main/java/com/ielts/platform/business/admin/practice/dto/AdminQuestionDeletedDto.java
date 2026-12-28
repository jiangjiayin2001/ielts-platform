package com.ielts.platform.business.admin.practice.dto;

/**
 * {@code data} object of
 * {@code DELETE /api/v1/admin/practice/question-sets/{questionSetId}/questions/{questionId}}.
 */
public record AdminQuestionDeletedDto(
        boolean deleted
) {
}
