package com.ielts.platform.business.dashboard.dto;

import com.ielts.platform.business.goals.dto.LearningGoalsDto;

import java.math.BigDecimal;
import java.util.List;

/**
 * Data payload of {@code GET /api/v1/dashboard}: goal snapshot, today's tasks, overall totals,
 * four fixed skill rows and the latest five submitted sessions.
 */
public record DashboardDataDto(
        LearningGoalsDto goals,
        TodayDto today,
        OverallDto overall,
        List<SkillStatDto> bySkill,
        List<RecentSessionDto> recentSessions
) {

    /** Today's counters; "today" is the learner's local calendar day converted to UTC. */
    public record TodayDto(
            int vocabReviewed,
            int vocabTarget,
            int questionsAnswered,
            int papersStarted
    ) {
    }

    /** Cumulative counters over submitted sessions only. */
    public record OverallDto(
            int papersCompleted,
            int questionsAnswered,
            BigDecimal correctRate
    ) {
    }

    /**
     * One row of the fixed four-skill table. {@code accuracy} is a 0–1 ratio with two decimals,
     * null when there is no gradable answer; WRITING and SPEAKING are always null.
     * {@code submittedSessions} counts the learner's SUBMITTED sessions for this skill.
     */
    public record SkillStatDto(
            String skill,
            int answered,
            int correct,
            BigDecimal accuracy,
            int submittedSessions
    ) {
    }

    /**
     * One row of the latest five submitted sessions, newest first. {@code paperId} is set for
     * whole-paper sessions (真题模拟) and null for 题型精练 sessions; {@code questionSetId} is the
     * inverse. The client uses them to route to the matching result page.
     */
    public record RecentSessionDto(
            String sessionId,
            String title,
            String skill,
            String submittedAt,
            Integer scorePercent,
            int correctCount,
            int totalCount,
            boolean gradable,
            String paperId,
            String questionSetId
    ) {
    }
}
