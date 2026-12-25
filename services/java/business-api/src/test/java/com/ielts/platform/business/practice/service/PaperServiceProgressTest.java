package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.dto.PaperListDataDto;
import com.ielts.platform.business.practice.repository.PaperRepository;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

/**
 * T42 service tests for per-skill progress on {@code GET /api/v1/papers}: fixed four-skill
 * ordering, attempts / lastResult / band via EstimatedBandTable and inProgressSessionId.
 */
class PaperServiceProgressTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID PAPER_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");

    private PaperRepository repository;
    private PaperService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaperRepository.class);
        service = new PaperService(repository, new ObjectMapper());
        authenticate();
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("skills always contain four entries in order with zero progress when never practised")
    void fixedFourSkillsWithoutAttempts() {
        when(repository.findPapersWithParts()).thenReturn(List.of(paper()));
        when(repository.findSkillSummaries(List.of(PAPER_ID))).thenReturn(List.of(
                new PaperSkillSummaryRow(PAPER_ID, PracticeSkill.LISTENING, 40, 4, 2400)));
        when(repository.findPaperSessionProgress(STUDENT_ID)).thenReturn(List.of());

        PaperListDataDto data = service.listPapers();

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.skills()).extracting(skill -> skill.skill())
                    .containsExactly("LISTENING", "READING", "WRITING", "SPEAKING");
            assertThat(item.skills()).allSatisfy(skill -> {
                assertThat(skill.attempts()).isZero();
                assertThat(skill.lastResult()).isNull();
                assertThat(skill.inProgressSessionId()).isNull();
            });
            assertThat(item.skills().get(0).partCount()).isEqualTo(4);
            assertThat(item.skills().get(0).questionCount()).isEqualTo(40);
            assertThat(item.skills().get(1).partCount()).isZero();
            assertThat(item.skills().get(1).questionCount()).isZero();
            assertThat(item.skills().get(1).durationSeconds()).isEqualTo(3600);
            assertThat(item.skills().get(3).durationSeconds()).isEqualTo(900);
        });
    }

    @Test
    @DisplayName("per-skill attempts, lastResult percent, band and inProgressSessionId aggregate")
    void aggregatesPerSkillProgress() {
        when(repository.findPapersWithParts()).thenReturn(List.of(paper()));
        when(repository.findSkillSummaries(List.of(PAPER_ID))).thenReturn(List.of(
                new PaperSkillSummaryRow(PAPER_ID, PracticeSkill.READING, 10, 1, null),
                new PaperSkillSummaryRow(PAPER_ID, PracticeSkill.WRITING, 1, 1, null)));
        UUID olderInProgress = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001");
        UUID newerInProgress = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002");
        UUID latestSubmitted = UUID.fromString("aaaaaaaa-0000-4000-8000-000000000003");
        when(repository.findPaperSessionProgress(STUDENT_ID)).thenReturn(List.of(
                progress(UUID.randomUUID(), "READING", PracticeSessionStatus.SUBMITTED, 10, 2, 10,
                        "2026-12-23T01:00:00Z", "2026-12-23T02:00:00Z"),
                progress(latestSubmitted, "READING", PracticeSessionStatus.SUBMITTED, 10, 5, 10,
                        "2026-12-24T01:00:00Z", "2026-12-24T02:00:00Z"),
                progress(olderInProgress, "READING", PracticeSessionStatus.IN_PROGRESS, 10, null, 0,
                        "2026-12-25T01:00:00Z", null),
                progress(newerInProgress, "READING", PracticeSessionStatus.IN_PROGRESS, 10, null, 0,
                        "2026-12-25T02:00:00Z", null),
                progress(UUID.randomUUID(), "WRITING", PracticeSessionStatus.SUBMITTED, 1, 0, 0,
                        "2026-12-24T03:00:00Z", "2026-12-24T04:00:00Z")));

        PaperListDataDto data = service.listPapers();

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.skills()).hasSize(4);
            var reading = item.skills().get(1);
            assertThat(reading.skill()).isEqualTo("READING");
            assertThat(reading.attempts()).isEqualTo(2);
            assertThat(reading.lastResult()).isNotNull();
            assertThat(reading.lastResult().correct()).isEqualTo(5);
            assertThat(reading.lastResult().total()).isEqualTo(10);
            assertThat(reading.lastResult().percent()).isEqualTo(50);
            assertThat(reading.lastResult().band())
                    .isEqualTo(EstimatedBandTable.estimate(PracticeSkill.READING, 5, 10));
            assertThat(reading.lastResult().submittedAt()).isEqualTo("2026-12-24T02:00:00Z");
            assertThat(reading.lastResult().sessionId()).isEqualTo(latestSubmitted.toString());
            assertThat(reading.inProgressSessionId()).isEqualTo(newerInProgress.toString());

            var writing = item.skills().get(2);
            assertThat(writing.skill()).isEqualTo("WRITING");
            assertThat(writing.attempts()).isEqualTo(1);
            assertThat(writing.lastResult().percent()).isNull();
            assertThat(writing.lastResult().band()).isNull();
            assertThat(writing.lastResult().correct()).isZero();
            assertThat(writing.lastResult().total()).isEqualTo(1);
        });
    }

    private static PaperSessionProgressRow progress(
            UUID sessionId,
            String skill,
            PracticeSessionStatus status,
            int totalQuestions,
            Integer correctCount,
            int gradableCount,
            String startedAt,
            String submittedAt
    ) {
        return new PaperSessionProgressRow(
                sessionId, PAPER_ID, skill, status, totalQuestions, correctCount, gradableCount,
                Instant.parse(startedAt), submittedAt == null ? null : Instant.parse(submittedAt));
    }

    private static ExamPaperRow paper() {
        return new ExamPaperRow(
                PAPER_ID,
                "自编模拟卷 1 · 完整一套",
                ExamModule.ACADEMIC,
                PaperLicenseStatus.UNRATED,
                "A self-made full mock paper",
                "自编模拟卷 1",
                Instant.parse("2026-12-01T00:00:00Z"));
    }

    private static void authenticate() {
        Jwt jwt = Jwt.withTokenValue("test-token")
                .header("alg", "HS256")
                .claim("sub", STUDENT_ID.toString())
                .claim("role", UserRole.STUDENT.name())
                .issuedAt(Instant.parse("2026-12-24T07:00:00Z"))
                .expiresAt(Instant.parse("2026-12-24T09:00:00Z"))
                .build();
        SecurityContextHolder.getContext().setAuthentication(new JwtAuthenticationToken(
                jwt, List.of(new SimpleGrantedAuthority(RoleAuthority.of(UserRole.STUDENT)))));
    }
}
