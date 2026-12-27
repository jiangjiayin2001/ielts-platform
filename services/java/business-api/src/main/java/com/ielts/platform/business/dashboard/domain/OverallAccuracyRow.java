package com.ielts.platform.business.dashboard.domain;

/** Overall gradable/correct question counters of the learner's submitted sessions. */
public record OverallAccuracyRow(
        int gradableCount,
        int correctCount
) {
}
