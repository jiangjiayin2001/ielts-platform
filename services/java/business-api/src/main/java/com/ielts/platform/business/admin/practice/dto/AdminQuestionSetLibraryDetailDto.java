package com.ielts.platform.business.admin.practice.dto;

import java.util.List;

/**
 * {@code data} object of {@code GET /api/v1/admin/question-sets/{id}} (T45): full metadata used to
 * prefill the edit dialog plus a read-only brief list of its questions. {@code sourceLabel} is the
 * raw per-set label (null/empty means "follow the parent exam paper"); full question editing stays
 * on the administrator question page.
 */
public record AdminQuestionSetLibraryDetailDto(
        String id,
        String title,
        String skill,
        String level,
        String partLabel,
        String instructions,
        String passageText,
        String audioUrl,
        String scene,
        String difficulty,
        boolean published,
        int sortOrder,
        String sourceLabel,
        String paperTitle,
        int questionCount,
        String updatedAt,
        List<AdminQuestionSetQuestionBriefDto> questions
) {
    public AdminQuestionSetLibraryDetailDto {
        questions = questions == null ? List.of() : List.copyOf(questions);
    }
}
