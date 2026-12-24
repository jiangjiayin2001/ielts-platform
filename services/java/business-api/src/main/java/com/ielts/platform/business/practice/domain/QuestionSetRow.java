package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * One published question set as listed to a learner. {@code questionCount} is computed by the
 * query (never stored) so the list stays correct after content edits.
 */
public record QuestionSetRow(
        UUID id,
        String title,
        PracticeSkill skill,
        String level,
        int questionCount
) {
}
