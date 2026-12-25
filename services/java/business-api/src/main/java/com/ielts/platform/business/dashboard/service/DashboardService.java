package com.ielts.platform.business.dashboard.service;

import com.ielts.platform.business.dashboard.domain.OverallAccuracyRow;
import com.ielts.platform.business.dashboard.domain.RecentSessionRow;
import com.ielts.platform.business.dashboard.domain.SkillStatRow;
import com.ielts.platform.business.dashboard.dto.DashboardDataDto;
import com.ielts.platform.business.dashboard.repository.DashboardRepository;
import com.ielts.platform.business.goals.service.GoalsService;
import com.ielts.platform.business.identity.security.CurrentUser;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Learner dashboard (T38): one response with the learning goals, today's tasks, overall totals,
 * the fixed four-skill table and the latest five submitted sessions.
 *
 * <p>All numbers come from real persisted rows; empty data yields zeros, never placeholder text.
 * "Today" is the learner's local calendar day (timezone from {@code user_profiles}, falling back
 * to Asia/Shanghai) converted to a UTC half-open interval before querying.
 */
@Service
public class DashboardService {

    private static final int VOCAB_TARGET = 20;
    private static final int RECENT_LIMIT = 5;
    private static final DateTimeFormatter UTC_SECONDS =
            DateTimeFormatter.ofPattern("yyyy-MM-dd'T'HH:mm:ss'Z'").withZone(ZoneOffset.UTC);

    private final DashboardRepository repository;
    private final GoalsService goalsService;

    public DashboardService(DashboardRepository repository, GoalsService goalsService) {
        this.repository = repository;
        this.goalsService = goalsService;
    }

    @PreAuthorize("hasRole('STUDENT')")
    public DashboardDataDto getDashboard() {
        UUID userId = requireStudentId();

        DashboardDataDto.TodayDto today = loadToday(userId);
        DashboardDataDto.OverallDto overall = loadOverall(userId);
        List<DashboardDataDto.SkillStatDto> bySkill = loadBySkill(userId);
        List<DashboardDataDto.RecentSessionDto> recentSessions = loadRecentSessions(userId);
        return new DashboardDataDto(
                goalsService.getGoals(),
                today,
                overall,
                bySkill,
                recentSessions);
    }

    private DashboardDataDto.TodayDto loadToday(UUID userId) {
        ZoneId zone = GoalsService.resolveZone(repository.findUserTimezone(userId));
        LocalDate localToday = LocalDate.now(zone);
        Instant startUtc = localToday.atStartOfDay(zone).toInstant();
        Instant endUtc = localToday.plusDays(1).atStartOfDay(zone).toInstant();
        return new DashboardDataDto.TodayDto(
                repository.countTodayVocabReviewed(userId, startUtc, endUtc),
                VOCAB_TARGET,
                repository.countTodayQuestionsAnswered(userId, startUtc, endUtc),
                repository.countTodayPapersStarted(userId, startUtc, endUtc));
    }

    private DashboardDataDto.OverallDto loadOverall(UUID userId) {
        int papersCompleted = repository.countCompletedPapers(userId);
        int questionsAnswered = repository.countSubmittedQuestions(userId);
        OverallAccuracyRow accuracy = repository.findOverallAccuracy(userId);
        BigDecimal correctRate = accuracy == null || accuracy.gradableCount() <= 0
                ? null
                : ratio(accuracy.correctCount(), accuracy.gradableCount());
        return new DashboardDataDto.OverallDto(papersCompleted, questionsAnswered, correctRate);
    }

    private List<DashboardDataDto.SkillStatDto> loadBySkill(UUID userId) {
        Map<String, SkillStatRow> rowsBySkill = new HashMap<>();
        for (SkillStatRow row : repository.findSkillStats(userId)) {
            if (row != null && row.skill() != null) {
                rowsBySkill.put(row.skill(), row);
            }
        }
        List<DashboardDataDto.SkillStatDto> result =
                new ArrayList<>(PracticeSkill.values().length);
        for (PracticeSkill skill : PracticeSkill.values()) {
            SkillStatRow row = rowsBySkill.get(skill.name());
            int answered = row == null ? 0 : row.answered();
            int correct = row == null ? 0 : row.correct();
            int gradableAnswered = row == null ? 0 : row.gradableAnswered();
            int submittedSessions = row == null ? 0 : row.submittedSessions();
            BigDecimal accuracy = null;
            if (skill != PracticeSkill.WRITING
                    && skill != PracticeSkill.SPEAKING
                    && gradableAnswered > 0) {
                accuracy = ratio(correct, gradableAnswered);
            }
            result.add(new DashboardDataDto.SkillStatDto(
                    skill.name(), answered, correct, accuracy, submittedSessions));
        }
        return result;
    }

    private List<DashboardDataDto.RecentSessionDto> loadRecentSessions(UUID userId) {
        List<DashboardDataDto.RecentSessionDto> result = new ArrayList<>();
        for (RecentSessionRow row : repository.findRecentSessions(userId, RECENT_LIMIT)) {
            result.add(toRecentSession(row));
        }
        return result;
    }

    private static DashboardDataDto.RecentSessionDto toRecentSession(RecentSessionRow row) {
        int correct = row.correctCount() == null ? 0 : row.correctCount();
        Integer scorePercent = row.gradableCount() <= 0
                ? null
                : Integer.valueOf((int) Math.round(correct * 100.0 / row.gradableCount()));
        return new DashboardDataDto.RecentSessionDto(
                row.sessionId().toString(),
                row.title(),
                row.skill(),
                row.submittedAt() == null ? null : UTC_SECONDS.format(row.submittedAt()),
                scorePercent,
                correct,
                row.totalQuestions(),
                row.gradableCount() > 0,
                row.paperId(),
                row.questionSetId());
    }

    private static BigDecimal ratio(int numerator, int denominator) {
        return BigDecimal.valueOf(numerator)
                .divide(BigDecimal.valueOf(denominator), 2, RoundingMode.HALF_UP);
    }

    private UUID requireStudentId() {
        UUID userId = CurrentUser.requireUserId();
        if (CurrentUser.requireRole() != UserRole.STUDENT) {
            // Defense in depth: ADMIN tokens are rejected here even if the HTTP rule were relaxed.
            throw new AccessDeniedException("Access is denied.");
        }
        return userId;
    }
}
