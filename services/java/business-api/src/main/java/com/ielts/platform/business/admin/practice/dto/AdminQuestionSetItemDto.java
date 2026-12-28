package com.ielts.platform.business.admin.practice.dto;

/** One item of {@code GET /api/v1/admin/question-sets} and the PATCH response. */
public record AdminQuestionSetItemDto(
        String id,
        String title,
        String skill,
        String partLabel,
        String paperTitle,
        String sourceLabel,
        String scene,
        String difficulty,
        boolean published,
        int sortOrder,
        int questionCount,
        String updatedAt,
        String instructions,
        boolean hasAudio
) {
}
