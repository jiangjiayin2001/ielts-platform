package com.ielts.platform.business.dashboard.repository;

import com.ielts.platform.business.dashboard.domain.OverallAccuracyRow;
import com.ielts.platform.business.dashboard.domain.RecentSessionRow;
import com.ielts.platform.business.dashboard.domain.SkillStatRow;
import com.ielts.platform.business.dashboard.mapper.DashboardMapper;
import org.springframework.stereotype.Repository;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

/**
 * Thin MyBatis implementation of {@link DashboardRepository}; SQL lives in
 * {@code mappers/dashboard/DashboardMapper.xml}.
 */
@Repository
public class MyBatisDashboardRepository implements DashboardRepository {

    private static final String MISSING_TITLE = "已下架题集";

    private final DashboardMapper mapper;

    public MyBatisDashboardRepository(DashboardMapper mapper) {
        this.mapper = mapper;
    }

    @Override
    public String findUserTimezone(UUID userId) {
        return mapper.selectUserTimezone(userId.toString());
    }

    @Override
    public int countTodayVocabReviewed(UUID userId, Instant startUtc, Instant endUtc) {
        return mapper.countTodayVocabReviewed(userId.toString(), startUtc, endUtc);
    }

    @Override
    public int countTodayQuestionsAnswered(UUID userId, Instant startUtc, Instant endUtc) {
        return mapper.countTodayQuestionsAnswered(userId.toString(), startUtc, endUtc);
    }

    @Override
    public int countTodayPapersStarted(UUID userId, Instant startUtc, Instant endUtc) {
        return mapper.countTodayPapersStarted(userId.toString(), startUtc, endUtc);
    }

    @Override
    public int countCompletedPapers(UUID userId) {
        return mapper.countCompletedPapers(userId.toString());
    }

    @Override
    public int countSubmittedQuestions(UUID userId) {
        return mapper.countSubmittedQuestions(userId.toString());
    }

    @Override
    public OverallAccuracyRow findOverallAccuracy(UUID userId) {
        OverallAccuracyRow row = mapper.selectOverallAccuracy(userId.toString());
        return row == null ? new OverallAccuracyRow(0, 0) : row;
    }

    @Override
    public List<SkillStatRow> findSkillStats(UUID userId) {
        List<SkillStatRow> rows = mapper.selectSkillStats(userId.toString());
        return rows == null ? List.of() : rows;
    }

    @Override
    public List<RecentSessionRow> findRecentSessions(UUID userId, int limit) {
        List<RecentSessionRow> rows = mapper.selectRecentSessions(
                userId.toString(), MISSING_TITLE, limit);
        return rows == null ? List.of() : rows;
    }
}
