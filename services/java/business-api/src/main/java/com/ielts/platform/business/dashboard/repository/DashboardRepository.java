package com.ielts.platform.business.dashboard.repository;

import com.ielts.platform.business.dashboard.domain.OverallAccuracyRow;
import com.ielts.platform.business.dashboard.domain.RecentSessionRow;
import com.ielts.platform.business.dashboard.domain.SkillStatRow;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Persistence port of the learner dashboard. Every method takes the user id explicitly so
 * ownership can never be inferred from request input.
 */
public interface DashboardRepository {

    /** Returns {@code user_profiles.timezone} for the learner, or null when no profile row exists. */
    String findUserTimezone(UUID userId);

    int countTodayVocabReviewed(UUID userId, Instant startUtc, Instant endUtc);

    int countTodayQuestionsAnswered(UUID userId, Instant startUtc, Instant endUtc);

    int countTodayPapersStarted(UUID userId, Instant startUtc, Instant endUtc);

    int countCompletedPapers(UUID userId);

    int countSubmittedQuestions(UUID userId);

    OverallAccuracyRow findOverallAccuracy(UUID userId);

    List<SkillStatRow> findSkillStats(UUID userId);

    List<RecentSessionRow> findRecentSessions(UUID userId, int limit);
}
