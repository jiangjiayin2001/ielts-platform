package com.ielts.platform.business.goals.service;

import com.ielts.platform.business.goals.domain.LearningGoalsRow;
import com.ielts.platform.business.goals.dto.LearningGoalsDto;
import com.ielts.platform.business.goals.dto.UpdateGoalsRequest;
import com.ielts.platform.business.goals.repository.LearningGoalsRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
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
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/** Service rules of T38 learning goals: validation, empty state, countdown and audit. */
class GoalsServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final ZoneId SHANGHAI = ZoneId.of("Asia/Shanghai");

    private LearningGoalsRepository repository;
    private AuditLogRepository auditLogRepository;
    private GoalsService service;

    @BeforeEach
    void setUp() {
        repository = mock(LearningGoalsRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        service = new GoalsService(repository, auditLogRepository);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("GET returns an all-null payload when the learner never saved goals")
    void getReturnsEmptyGoalWhenNeverSet() {
        when(repository.findGoals(STUDENT_ID)).thenReturn(Optional.empty());

        LearningGoalsDto data = service.getGoals();

        assertThat(data.targetOverall()).isNull();
        assertThat(data.targetListening()).isNull();
        assertThat(data.targetReading()).isNull();
        assertThat(data.targetWriting()).isNull();
        assertThat(data.targetSpeaking()).isNull();
        assertThat(data.examDate()).isNull();
        assertThat(data.dailyMinutes()).isNull();
        assertThat(data.daysUntilExam()).isNull();
        assertThat(data.updatedAt()).isNull();
    }

    @Test
    @DisplayName("PUT validates score range, 0.5 step, dailyMinutes and examDate format")
    void putRejectsInvalidValues() {
        assertViolation(request("9.5", null, null, null, null, null, null), "targetOverall");
        assertViolation(request("-0.5", null, null, null, null, null, null), "targetOverall");
        assertViolation(request(null, "0.37", null, null, null, null, null), "targetListening");
        assertViolation(request(null, null, null, null, null, null, 14), "dailyMinutes");
        assertViolation(request(null, null, null, null, null, null, 721), "dailyMinutes");
        assertViolation(request(null, null, null, null, null, "2026/01/01", null), "examDate");
        verify(repository, never()).upsertGoals(any());
        verify(auditLogRepository, never()).record(any());
    }

    @Test
    @DisplayName("PUT replaces all fields, records GOAL_UPDATE and returns the countdown")
    void putSavesGoalAndRecordsAudit() {
        ZoneId zone = SHANGHAI;
        LocalDate examDate = LocalDate.now(zone).plusDays(10);
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("Asia/Shanghai");

        UpdateGoalsRequest body = new UpdateGoalsRequest(
                new BigDecimal("7"),
                new BigDecimal("7.5"),
                new BigDecimal("8.0"),
                new BigDecimal("6.5"),
                new BigDecimal("6.0"),
                examDate.toString(),
                90);
        LearningGoalsDto data = service.updateGoals(body, "203.0.113.10");

        ArgumentCaptor<LearningGoalsRow> rowCaptor = ArgumentCaptor.forClass(LearningGoalsRow.class);
        verify(repository).upsertGoals(rowCaptor.capture());
        LearningGoalsRow saved = rowCaptor.getValue();
        assertThat(saved.userId()).isEqualTo(STUDENT_ID);
        assertThat(saved.targetOverall()).isEqualByComparingTo("7.0");
        assertThat(saved.targetListening()).isEqualByComparingTo("7.5");
        assertThat(saved.targetReading()).isEqualByComparingTo("8.0");
        assertThat(saved.targetWriting()).isEqualByComparingTo("6.5");
        assertThat(saved.targetSpeaking()).isEqualByComparingTo("6.0");
        assertThat(saved.examDate()).isEqualTo(examDate);
        assertThat(saved.dailyMinutes()).isEqualTo(90);
        assertThat(saved.createdAt()).isEqualTo(saved.updatedAt());

        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        AuditEntry audit = auditCaptor.getValue();
        assertThat(audit.action()).isEqualTo(GoalsService.ACTION_GOAL_UPDATE);
        assertThat(audit.actorUserId()).isEqualTo(STUDENT_ID);
        assertThat(audit.actorRole()).isEqualTo("STUDENT");
        assertThat(audit.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
        assertThat(audit.ipAddress()).isEqualTo("203.0.113.10");

        assertThat(data.examDate()).isEqualTo(examDate.toString());
        assertThat(data.daysUntilExam()).isEqualTo(10L);
        assertThat(data.updatedAt()).endsWith("Z");
    }

    @Test
    @DisplayName("PUT with every field empty clears the goal and still records an audit row")
    void putClearsGoal() {
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("Asia/Shanghai");

        LearningGoalsDto data = service.updateGoals(
                new UpdateGoalsRequest(null, null, null, null, null, null, null), "203.0.113.10");

        ArgumentCaptor<LearningGoalsRow> rowCaptor = ArgumentCaptor.forClass(LearningGoalsRow.class);
        verify(repository).upsertGoals(rowCaptor.capture());
        LearningGoalsRow saved = rowCaptor.getValue();
        assertThat(saved.targetOverall()).isNull();
        assertThat(saved.examDate()).isNull();
        assertThat(saved.dailyMinutes()).isNull();
        assertThat(data.daysUntilExam()).isNull();
        assertThat(data.updatedAt()).endsWith("Z");

        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().note()).isEqualTo("Learning goals cleared.");
    }

    @Test
    @DisplayName("daysUntilExam is positive in the future, 0 today and negative in the past")
    void daysUntilExamCoversFutureTodayAndPast() {
        LocalDate today = LocalDate.now(SHANGHAI);
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("Asia/Shanghai");

        assertThat(daysFor(today.plusDays(5))).isEqualTo(5L);
        assertThat(daysFor(today)).isEqualTo(0L);
        assertThat(daysFor(today.minusDays(3))).isEqualTo(-3L);
    }

    @Test
    @DisplayName("an invalid timezone falls back to Asia/Shanghai")
    void invalidTimezoneFallsBackToShanghai() {
        LocalDate today = LocalDate.now(SHANGHAI);
        when(repository.findGoals(STUDENT_ID)).thenReturn(Optional.of(row(today.plusDays(2))));
        when(repository.findUserTimezone(STUDENT_ID)).thenReturn("Not/AZone");

        assertThat(service.getGoals().daysUntilExam()).isEqualTo(2L);
    }

    @Test
    @DisplayName("an ADMIN token cannot read or update goals")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(service::getGoals).isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.updateGoals(
                new UpdateGoalsRequest(null, null, null, null, null, null, null), "203.0.113.10"))
                .isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).findGoals(any());
        verify(repository, never()).upsertGoals(any());
    }

    private Long daysFor(LocalDate examDate) {
        when(repository.findGoals(STUDENT_ID)).thenReturn(Optional.of(row(examDate)));
        return service.getGoals().daysUntilExam();
    }

    private static LearningGoalsRow row(LocalDate examDate) {
        Instant created = Instant.parse("2026-12-24T08:00:00Z");
        return new LearningGoalsRow(
                STUDENT_ID,
                new BigDecimal("7.0"),
                null,
                null,
                null,
                null,
                examDate,
                60,
                created,
                created);
    }

    private void assertViolation(UpdateGoalsRequest request, String field) {
        assertThatThrownBy(() -> service.updateGoals(request, "203.0.113.10"))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authException = (AuthException) ex;
                    assertThat(authException.code()).isEqualTo("VALIDATION_ERROR");
                    assertThat(authException.details())
                            .extracting("field")
                            .contains(field);
                });
    }

    private static UpdateGoalsRequest request(
            String overall,
            String listening,
            String reading,
            String writing,
            String speaking,
            String examDate,
            Integer dailyMinutes
    ) {
        return new UpdateGoalsRequest(
                overall == null ? null : new BigDecimal(overall),
                listening == null ? null : new BigDecimal(listening),
                reading == null ? null : new BigDecimal(reading),
                writing == null ? null : new BigDecimal(writing),
                speaking == null ? null : new BigDecimal(speaking),
                examDate,
                dailyMinutes);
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
