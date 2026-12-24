package com.ielts.platform.business.practice.dto;

/**
 * One skill available inside a paper. {@code durationSeconds} is the effective limit: the largest
 * part duration, or the default for the skill when no part fills one.
 */
public record PaperSkillSummaryDto(
        String skill,
        int questionCount,
        int partCount,
        int durationSeconds
) {
}
