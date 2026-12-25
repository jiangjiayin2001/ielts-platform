package com.ielts.platform.business.practice.dto;

import java.util.List;

/**
 * One row of {@code GET /api/v1/practice/question-sets}. {@code audioUrl} is the optional relative
 * address of a self-made listening audio file, {@code null} for sets without audio.
 *
 * <p>Progress fields are scoped to the authenticated learner: {@code attempts} counts submitted
 * attempts, {@code lastResult} is the most recent submitted attempt, {@code inProgressSessionId}
 * is the newest IN_PROGRESS session of this set (or null) and {@code bestPercent} is the highest
 * historical score percentage (null when no gradable attempt exists).
 */
public record QuestionSetSummaryDto(
        String id,
        String title,
        String skill,
        String level,
        String audioUrl,
        String scene,
        String difficulty,
        int questionCount,
        List<String> questionTypes,
        String paperId,
        String paperTitle,
        String sourceLabel,
        String paperTestLabel,
        String partLabel,
        boolean published,
        int attempts,
        PracticeDrillLastResultDto lastResult,
        String inProgressSessionId,
        Integer bestPercent,
        String instructions,
        String passageText
) {
    public QuestionSetSummaryDto {
        questionTypes = questionTypes == null ? List.of() : List.copyOf(questionTypes);
    }
}
