package com.ielts.platform.business.admin.service;

import com.ielts.platform.business.admin.config.AdminProperties;
import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.admin.repository.AdminStudentRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.repository.RefreshTokenRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AuthAuditLogger;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.repository.PracticeRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;

import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of {@code GET /api/v1/admin/students/{studentId}/practice-history}: ownership is
 * the target student id, only submitted attempts are queried with the fixed limit, and the shared
 * practice-history mapping keeps score / pending-review semantics identical to the learner page.
 */
class AdminStudentPracticeHistoryServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID SESSION_ONE = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID SESSION_TWO = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String CLIENT_IP = "203.0.113.77";

    private AdminStudentRepository studentRepository;
    private PracticeRepository practiceRepository;
    private RefreshTokenRepository refreshTokenRepository;
    private AuthAuditLogger auditLogger;
    private AdminStudentService service;

    @BeforeEach
    void setUp() {
        studentRepository = mock(AdminStudentRepository.class);
        practiceRepository = mock(PracticeRepository.class);
        refreshTokenRepository = mock(RefreshTokenRepository.class);
        auditLogger = mock(AuthAuditLogger.class);
        service = new AdminStudentService(
                studentRepository,
                practiceRepository,
                refreshTokenRepository,
                auditLogger,
                new AdminProperties(),
                new StudentExportWriter());
        authenticate(UserRole.ADMIN);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("returns the target student's submitted attempts with shared score and pending rules")
    void returnsSubmittedHistoryForTargetStudent() {
        when(studentRepository.findStudentById(eq(STUDENT_ID), any()))
                .thenReturn(Optional.of(student()));
        when(practiceRepository.findSubmittedHistory(
                STUDENT_ID, PracticeSessionStatus.SUBMITTED.toDatabase(), 20))
                .thenReturn(List.of(
                        new PracticeHistoryRow(SESSION_ONE, "写作练习一", "WRITING",
                                Instant.parse("2026-12-24T08:10:00Z"), 1, 0, 0, 90),
                        new PracticeHistoryRow(SESSION_TWO, "阅读练习一", "READING",
                                Instant.parse("2026-12-24T08:05:00Z"), 2, 2, 1, 125)));

        PracticeHistoryDataDto history = service.getStudentPracticeHistory(
                STUDENT_ID.toString(), CLIENT_IP);

        assertThat(history.items()).hasSize(2);
        assertThat(history.items().get(0).sessionId()).isEqualTo(SESSION_ONE.toString());
        assertThat(history.items().get(0).questionSetTitle()).isEqualTo("写作练习一");
        assertThat(history.items().get(0).skill()).isEqualTo("WRITING");
        assertThat(history.items().get(0).scorePercent()).isNull();
        assertThat(history.items().get(0).elapsedSeconds()).isEqualTo(90);
        assertThat(history.items().get(1).scorePercent()).isEqualTo(50);
        assertThat(history.items().get(1).skill()).isEqualTo("READING");
        assertThat(history.items().get(1).submittedAt()).isEqualTo("2026-12-24T08:05:00Z");

        verify(practiceRepository).findSubmittedHistory(
                STUDENT_ID, PracticeSessionStatus.SUBMITTED.toDatabase(), 20);
        verify(auditLogger).record(
                eq(AdminStudentService.ACTION_PRACTICE_HISTORY),
                eq(ADMIN_ID),
                eq("ADMIN"),
                eq(STUDENT_ID),
                eq(AuditEntry.RESULT_SUCCESS),
                eq(CLIENT_IP),
                isNull());
    }

    @Test
    @DisplayName("returns an empty array when the student has no submitted attempts")
    void returnsEmptyArrayWithoutAttempts() {
        when(studentRepository.findStudentById(eq(STUDENT_ID), any()))
                .thenReturn(Optional.of(student()));
        when(practiceRepository.findSubmittedHistory(
                STUDENT_ID, PracticeSessionStatus.SUBMITTED.toDatabase(), 20))
                .thenReturn(List.of());

        PracticeHistoryDataDto history = service.getStudentPracticeHistory(
                STUDENT_ID.toString(), CLIENT_IP);

        assertThat(history.items()).isEmpty();
    }

    @Test
    @DisplayName("unknown student returns 404 STUDENT_NOT_FOUND and never queries practice rows")
    void unknownStudentReturns404() {
        when(studentRepository.findStudentById(eq(STUDENT_ID), any())).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getStudentPracticeHistory(STUDENT_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status().value()).isEqualTo(404);
                    assertThat(adminEx.code()).isEqualTo(AdminErrorCodes.STUDENT_NOT_FOUND);
                });

        verify(practiceRepository, never()).findSubmittedHistory(any(), anyString(), anyInt());
        verify(auditLogger).record(
                eq(AdminStudentService.ACTION_PRACTICE_HISTORY),
                eq(ADMIN_ID),
                eq("ADMIN"),
                eq(STUDENT_ID),
                eq(AuditEntry.RESULT_FAILURE),
                eq(CLIENT_IP),
                isNull());
    }

    private static AdminStudentRecord student() {
        return new AdminStudentRecord(
                STUDENT_ID,
                "learner@example.com",
                "小明",
                StudentStatus.ACTIVE,
                UserRole.STUDENT,
                "Asia/Shanghai",
                "zh-CN",
                Instant.parse("2026-12-20T08:00:00Z"),
                null,
                0);
    }

    private static void authenticate(UserRole role) {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", ADMIN_ID.toString())
                .claim("role", role.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(role)))));
    }
}
