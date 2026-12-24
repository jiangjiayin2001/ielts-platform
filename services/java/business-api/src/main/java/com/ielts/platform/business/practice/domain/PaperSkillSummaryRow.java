package com.ielts.platform.business.practice.domain;

import java.util.UUID;

/**
 * Aggregated per-skill view of one paper's parts: number of questions, number of parts and the
 * largest part duration (null when no part fills a duration).
 */
public record PaperSkillSummaryRow(
        UUID paperId,
        PracticeSkill skill,
        int questionCount,
        int partCount,
        Integer durationSeconds
) {
}
