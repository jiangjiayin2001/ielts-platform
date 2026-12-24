package com.ielts.platform.business.practice.dto;

/**
 * One row of {@code GET /api/v1/practice/question-sets}. {@code audioUrl} is the optional relative
 * address of a self-made listening audio file, {@code null} for sets without audio.
 */
public record QuestionSetSummaryDto(
        String id,
        String title,
        String skill,
        String level,
        String audioUrl,
        int questionCount
) {
}
