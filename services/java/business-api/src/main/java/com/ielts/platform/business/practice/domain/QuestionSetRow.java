package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * One published question set as listed to a learner. {@code questionCount} is computed by the
 * query (never stored) so the list stays correct after content edits. {@code audioUrl} is the
 * optional relative address of a self-made listening audio file.
 */
public record QuestionSetRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        String audioUrl,
        int questionCount
) {
}
