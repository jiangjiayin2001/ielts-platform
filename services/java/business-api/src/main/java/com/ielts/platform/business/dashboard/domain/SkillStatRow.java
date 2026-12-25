package com.ielts.platform.business.dashboard.domain;

/** Aggregated counters of one skill: answer totals plus submitted session count. */
public record SkillStatRow(
        String skill,
        int answered,
        int correct,
        int gradableAnswered,
        int submittedSessions
) {
}
