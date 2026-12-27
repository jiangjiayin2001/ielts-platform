package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * One paper part / passage / task ({@code question_sets} row whose {@code paper_id} is set).
 * Legacy standalone sets leave all paper columns NULL.
 */
public record PaperPartRow(
        UUID id,
        UUID paperId,
        PracticeSkill skill,
        Integer partOrder,
        String partLabel,
        String title,
        String level,
        String instructions,
        String passageText,
        String audioUrl,
        Integer durationSeconds
) {
}
