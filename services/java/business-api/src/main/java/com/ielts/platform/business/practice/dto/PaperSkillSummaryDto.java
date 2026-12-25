package com.ielts.platform.business.practice.dto;

/**
 * One skill inside a paper. {@code durationSeconds} is the effective limit: the largest part
 * duration, or the default for the skill when no part fills one.
 *
 * <p>{@code attempts} counts the learner's SUBMITTED attempts for this paper + skill,
 * {@code lastResult} is the most recent one (null when never submitted) and
 * {@code inProgressSessionId} is the learner's newest IN_PROGRESS session for this skill (or null).
 */
public record PaperSkillSummaryDto(
        String skill,
        int questionCount,
        int partCount,
        int durationSeconds,
        int attempts,
        PaperSkillLastResultDto lastResult,
        String inProgressSessionId
) {
    /** Legacy constructor for admin paper views that do not carry learner progress. */
    public PaperSkillSummaryDto(String skill, int questionCount, int partCount, int durationSeconds) {
        this(skill, questionCount, partCount, durationSeconds, 0, null, null);
    }
}
