package com.ielts.platform.business.dashboard.service;

import com.ielts.platform.business.dashboard.domain.OverallAccuracyRow;
import com.ielts.platform.business.dashboard.domain.RecentSessionRow;
import com.ielts.platform.business.dashboard.domain.SkillStatRow;
import com.ielts.platform.business.dashboard.dto.DashboardDataDto;
import com.ielts.platform.business.dashboard.repository.DashboardRepository;
import com.ielts.platform.business.goals.dto.LearningGoalsDto;
import com.ielts.platform.business.goals.service.GoalsService;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneId;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service rules of T38 dashboard: zeros, fixed four skills, ratios and timezone window. */
class DashboardServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private DashboardRepository repository;
    private GoalsService goalsService;
    private DashboardService service;

    @BeforeEach
    void setUp() {
        repository = mock(DashboardRepository.class);
        goalsService = mock(GoalsService.class);
        service = new DashboardService(repository, goalsService);
        when(goalsService.getGoals()).thenReturn(goals());
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("Asia/Shanghai");
        when(repository.countTodayVocabReviewed(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countTodayQuestionsAnswered(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countTodayPapersStarted(eq(STUDENT_ID), any(), any())).thenReturn(0);
        when(repository.countCompletedPapers(STUDENT_ID)).thenReturn(0);
        when(repository.countSubmittedQuestions(STUDENT_ID)).thenReturn(0);
        when(repository.findOverallAccuracy(STUDENT_ID)).thenReturn(new OverallAccuracyRow(0, 0));
        when(repository.findSkillStats(STUDENT_ID)).thenReturn(List.of());
        when(repository.findRecentSessions(STUDENT_ID, 5)).thenReturn(List.of());
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void emptyDashboardReturnsZerosAndFourFixedSkills() {
        DashboardDataDto data = service.getDashboard();

        assertThat(data.goals()).isNotNull();
        assertThat(data.today().vocabReviewed()).isZero();
        assertThat(data.today().vocabTarget()).isEqualTo(20);
        assertThat(data.today().questionsAnswered()).isZero();
        assertThat(data.today().papersStarted()).isZero();
        assertThat(data.overall().papersCompleted()).isZero();
        assertThat(data.overall().questionsAnswered()).isZero();
        assertThat(data.overall().correctRate()).isNull();
        assertThat(data.bySkill())
                .extracting(DashboardDataDto.SkillStatDto::skill)
                .containsExactly("LISTENING", "READING", "WRITING", "SPEAKING");
        for (DashboardDataDto.SkillStatDto row : data.bySkill()) {
            assertThat(row.answered()).isZero();
            assertThat(row.correct()).isZero();
            assertThat(row.accuracy()).isNull();
            assertThat(row.submittedSessions()).isZero();
        }
        assertThat(data.recentSessions()).isEmpty();
    }

    @Test
    void aggregatesRatiosAndRecentSessions() {
        when(repository.countTodayVocabReviewed(eq(STUDENT_ID), any(), any())).thenReturn(12);
        when(repository.countTodayQuestionsAnswered(eq(STUDENT_ID), any(), any())).thenReturn(8);
        when(repository.countTodayPapersStarted(eq(STUDENT_ID), any(), any())).thenReturn(1);
        when(repository.countCompletedPapers(STUDENT_ID)).thenReturn(2);
        when(repository.countSubmittedQuestions(STUDENT_ID)).thenReturn(8);
        when(repository.findOverallAccuracy(STUDENT_ID)).thenReturn(new OverallAccuracyRow(4, 3));
        when(repository.findSkillStats(STUDENT_ID)).thenReturn(List.of(
                new SkillStatRow("LISTENING", 4, 3, 4, 2),
                new SkillStatRow("READING", 2, 1, 2, 1),
                new SkillStatRow("WRITING", 2, 0, 0, 1)));
        when(repository.findRecentSessions(STUDENT_ID, 5)).thenReturn(List.of(
                new RecentSessionRow(
                        SESSION_ID, "自编模拟卷 1 · 完整一套", "READING",
                        Instant.parse("2026-12-24T08:00:00Z"), 5, 4, 3,
                        "44444444-4444-4444-8444-444444444444", null),
                new RecentSessionRow(
                        UUID.fromString("33333333-3333-4333-8333-333333333333"),
                        "写作练习", "WRITING", Instant.parse("2026-12-23T08:00:00Z"), 1, 0, null,
                        null, "55555555-5555-4555-8555-555555555555")));

        DashboardDataDto data = service.getDashboard();

        assertThat(data.today().vocabReviewed()).isEqualTo(12);
        assertThat(data.today().questionsAnswered()).isEqualTo(8);
        assertThat(data.today().papersStarted()).isEqualTo(1);
        assertThat(data.overall().papersCompleted()).isEqualTo(2);
        assertThat(data.overall().questionsAnswered()).isEqualTo(8);
        assertThat(data.overall().correctRate()).isEqualByComparingTo("0.75");
        assertThat(data.bySkill()).hasSize(4);
        assertThat(data.bySkill().get(0).accuracy()).isEqualByComparingTo("0.75");
        assertThat(data.bySkill().get(0).submittedSessions()).isEqualTo(2);
        assertThat(data.bySkill().get(1).accuracy()).isEqualByComparingTo("0.50");
        assertThat(data.bySkill().get(1).submittedSessions()).isEqualTo(1);
        assertThat(data.bySkill().get(2).answered()).isEqualTo(2);
        assertThat(data.bySkill().get(2).accuracy()).isNull();
        assertThat(data.bySkill().get(2).submittedSessions()).isEqualTo(1);
        assertThat(data.bySkill().get(3).skill()).isEqualTo("SPEAKING");
        assertThat(data.bySkill().get(3).answered()).isZero();
        assertThat(data.bySkill().get(3).accuracy()).isNull();
        assertThat(data.bySkill().get(3).submittedSessions()).isZero();
        assertThat(data.recentSessions()).hasSize(2);
        DashboardDataDto.RecentSessionDto first = data.recentSessions().get(0);
        assertThat(first.sessionId()).isEqualTo(SESSION_ID.toString());
        assertThat(first.submittedAt()).isEqualTo("2026-12-24T08:00:00Z");
        assertThat(first.scorePercent()).isEqualTo(75);
        assertThat(first.correctCount()).isEqualTo(3);
        assertThat(first.totalCount()).isEqualTo(5);
        assertThat(first.gradable()).isTrue();
        assertThat(first.paperId()).isEqualTo("44444444-4444-4444-8444-444444444444");
        assertThat(first.questionSetId()).isNull();
        DashboardDataDto.RecentSessionDto second = data.recentSessions().get(1);
        assertThat(second.scorePercent()).isNull();
        assertThat(second.correctCount()).isZero();
        assertThat(second.gradable()).isFalse();
        assertThat(second.paperId()).isNull();
        assertThat(second.questionSetId()).isEqualTo("55555555-5555-4555-8555-555555555555");
    }

    @Test
    void todayWindowUsesLearnerLocalMidnightInUtc() {
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("America/New_York");

        service.getDashboard();

        ZoneId zone = ZoneId.of("America/New_York");
        Instant expectedStart = LocalDate.now(zone).atStartOfDay(zone).toInstant();
        ArgumentCaptor<Instant> startCaptor = ArgumentCaptor.forClass(Instant.class);
        ArgumentCaptor<Instant> endCaptor = ArgumentCaptor.forClass(Instant.class);
        verify(repository).countTodayVocabReviewed(
                eq(STUDENT_ID), startCaptor.capture(), endCaptor.capture());
        assertThat(startCaptor.getValue()).isEqualTo(expectedStart);
        assertThat(endCaptor.getValue()).isEqualTo(expectedStart.plusSeconds(24 * 60 * 60L));
    }

    @Test
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(service::getDashboard).isInstanceOf(AccessDeniedException.class);
    }

    private static LearningGoalsDto goals() {
        return new LearningGoalsDto(
                new BigDecimal("7.0"),
                null,
                null,
                null,
                null,
                "2027-01-09",
                60,
                16L,
                "2026-12-24T08:00:00Z");
    }

    private static void authenticate(UserRole role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", STUDENT_ID.toString())
                .claim("role", role.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)))));
    }
}
