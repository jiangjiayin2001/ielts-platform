package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDataDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperDetailDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartCreatedDto;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperPartRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperQuestionRequest;
import com.ielts.platform.business.admin.practice.dto.CreateAdminPaperRequest;
import com.ielts.platform.business.admin.practice.dto.PatchAdminPaperRequest;
import com.ielts.platform.business.admin.practice.repository.AdminPaperRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.ObjectMapper;

import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Service rules of administrator exam-paper management (T30): create + audit, batch part creation
 * with consecutive numbering, payload validation of the new question types, duplicate partOrder /
 * number conflicts as 409, and refusing to delete a paper that already has learner sessions.
 */
class AdminPaperServiceTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID PAPER_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID PART_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String CLIENT_IP = "203.0.113.88";
    private static final String CHOICE_CONTENT = "{\"prompt\":\"Question\",\"options\":[\"A\",\"B\"]}";
    private static final String CHOICE_ANSWER = "{\"value\":\"A\"}";

    private AdminPaperRepository repository;
    private AuditLogRepository auditLogRepository;
    private AdminPaperService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminPaperRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        service = new AdminPaperService(repository, auditLogRepository, new ObjectMapper());
        authenticate(UserRole.ADMIN);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("creating a paper defaults licenseStatus to UNRATED and writes one ADMIN_PAPER_CREATE audit row")
    void createsPaperAndAudits() {
        AdminPaperDataDto created = service.createPaper(
                new CreateAdminPaperRequest(
                        "  Cambridge 18 Test 1  ", "ACADEMIC", null, "  Mock paper  ", null),
                CLIENT_IP);

        ArgumentCaptor<ExamPaperRow> paperCaptor = ArgumentCaptor.forClass(ExamPaperRow.class);
        verify(repository).createPaper(paperCaptor.capture());
        ExamPaperRow row = paperCaptor.getValue();
        assertThat(row.title()).isEqualTo("Cambridge 18 Test 1");
        assertThat(row.module()).isEqualTo(ExamModule.ACADEMIC);
        assertThat(row.licenseStatus()).isEqualTo(PaperLicenseStatus.UNRATED);
        assertThat(row.description()).isEqualTo("Mock paper");
        assertThat(created.paper().id()).isEqualTo(row.id().toString());
        assertThat(created.paper().module()).isEqualTo("ACADEMIC");
        assertThat(created.paper().licenseStatus()).isEqualTo("UNRATED");

        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        AuditEntry entry = auditCaptor.getValue();
        assertThat(entry.action()).isEqualTo(AdminPaperService.ACTION_PAPER_CREATE);
        assertThat(entry.actorUserId()).isEqualTo(ADMIN_ID);
        assertThat(entry.actorRole()).isEqualTo(UserRole.ADMIN.name());
        assertThat(entry.ipAddress()).isEqualTo(CLIENT_IP);
        assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
        assertThat(entry.note()).contains(row.id().toString());
    }

    @Test
    @DisplayName("creating a paper with a source label returns it in the detail and PATCH updates it")
    void storesSourceLabelOnCreateAndPatch() {
        AdminPaperDataDto created = service.createPaper(
                new CreateAdminPaperRequest(
                        "Cambridge 18 Test 2", "ACADEMIC", null, null,
                        "  Cambridge IELTS 18 Test 2  "),
                CLIENT_IP);

        ArgumentCaptor<ExamPaperRow> createCaptor = ArgumentCaptor.forClass(ExamPaperRow.class);
        verify(repository).createPaper(createCaptor.capture());
        ExamPaperRow storedRow = createCaptor.getValue();
        assertThat(storedRow.sourceLabel()).isEqualTo("Cambridge IELTS 18 Test 2");
        assertThat(created.paper().sourceLabel()).isEqualTo("Cambridge IELTS 18 Test 2");

        when(repository.findPaper(storedRow.id())).thenReturn(Optional.of(storedRow));

        AdminPaperDataDto patched = service.patchPaper(
                storedRow.id().toString(),
                new PatchAdminPaperRequest(null, null, null, null, "  自编模拟卷 1  "),
                CLIENT_IP);

        ArgumentCaptor<ExamPaperRow> updateCaptor = ArgumentCaptor.forClass(ExamPaperRow.class);
        verify(repository).updatePaper(updateCaptor.capture());
        ExamPaperRow updatedRow = updateCaptor.getValue();
        assertThat(updatedRow.sourceLabel()).isEqualTo("自编模拟卷 1");
        assertThat(updatedRow.title()).isEqualTo("Cambridge 18 Test 2");
        assertThat(patched.paper().sourceLabel()).isEqualTo("自编模拟卷 1");
    }

    @Test
    @DisplayName("creating a paper with an illegal module fails with 400 VALIDATION_ERROR before any write")
    void rejectsIllegalModule() {
        assertThatThrownBy(() -> service.createPaper(
                new CreateAdminPaperRequest("Paper", "IB", null, null, null), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains("module");
                });
        verifyNoInteractions(repository, auditLogRepository);
    }

    @Test
    @DisplayName("addPart persists one part and ten consecutively numbered questions, then audits")
    void addsWholePartWithConsecutiveQuestions() {
        stubPaperForPart(0, List.of());

        AdminPaperPartCreatedDto created = service.addPart(
                PAPER_ID.toString(), listeningPart(1, listeningQuestions(1, 10)), CLIENT_IP);

        ArgumentCaptor<PaperPartRow> partCaptor = ArgumentCaptor.forClass(PaperPartRow.class);
        verify(repository).createPart(partCaptor.capture(), eq("INTERNAL"), eq(1), any(Instant.class));
        PaperPartRow part = partCaptor.getValue();
        assertThat(part.paperId()).isEqualTo(PAPER_ID);
        assertThat(part.skill()).isEqualTo(PracticeSkill.LISTENING);
        assertThat(part.partOrder()).isEqualTo(1);
        assertThat(part.partLabel()).isEqualTo("Part 1");
        assertThat(part.title()).isEqualTo("Library enquiry");
        assertThat(part.durationSeconds()).isEqualTo(2400);

        ArgumentCaptor<PaperQuestionRow> questionCaptor = ArgumentCaptor.forClass(PaperQuestionRow.class);
        verify(repository, times(10)).createQuestion(eq(part.id()), questionCaptor.capture(), any(Instant.class));
        List<PaperQuestionRow> questions = questionCaptor.getAllValues();
        assertThat(questions).extracting(PaperQuestionRow::number).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(questions).extracting(PaperQuestionRow::seq).containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(questions).allSatisfy(q -> assertThat(q.type()).isEqualTo(QuestionType.SINGLE_CHOICE));
        assertThat(created.partId()).isEqualTo(part.id().toString());
        assertThat(created.questionCount()).isEqualTo(10);

        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AdminPaperService.ACTION_PAPER_PART_CREATE);
        assertThat(auditCaptor.getValue().note())
                .contains(PAPER_ID.toString())
                .contains(part.id().toString());
    }

    @Test
    @DisplayName("an invalid COMPLETION whose placeholders do not match blankCount fails with 400")
    void rejectsCompletionPlaceholderMismatch() {
        stubPaperForPart(0, List.of());
        CreateAdminPaperQuestionRequest badCompletion = new CreateAdminPaperQuestionRequest(
                1,
                "COMPLETION",
                "{\"prompt\":\"Write {{1}} here\",\"blankCount\":2}",
                "{\"values\":[\"one\",\"two\"]}",
                null);

        assertThatThrownBy(() -> service.addPart(
                PAPER_ID.toString(), partWithQuestions(1, List.of(badCompletion)), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains("content.prompt");
                });

        verify(repository, never()).createPart(any(), any(), anyInt(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("question numbers that are not consecutive fail with 400 and create nothing")
    void rejectsNonConsecutiveQuestionNumbers() {
        stubPaperForPart(0, List.of());
        List<CreateAdminPaperQuestionRequest> questions = List.of(
                choiceQuestion(1),
                choiceQuestion(3));

        assertThatThrownBy(() -> service.addPart(
                PAPER_ID.toString(), partWithQuestions(1, questions), CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains("questions.number");
                });

        verify(repository, never()).createPart(any(), any(), anyInt(), any());
        verify(repository, never()).createQuestion(any(), any(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("a duplicate partOrder inside the same paper and skill fails with 409")
    void rejectsDuplicatePartOrder() {
        stubPaperForPart(1, List.of());

        assertThatThrownBy(() -> service.addPart(
                PAPER_ID.toString(), listeningPart(1, listeningQuestions(1, 2)), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.PAPER_PART_CONFLICT);
                });

        verify(repository, never()).createPart(any(), any(), anyInt(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("a question number already used in the same paper and skill fails with 409")
    void rejectsOverlappingQuestionNumber() {
        stubPaperForPart(0, List.of(1));

        assertThatThrownBy(() -> service.addPart(
                PAPER_ID.toString(), listeningPart(2, listeningQuestions(1, 3)), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.PAPER_PART_CONFLICT);
                });

        verify(repository, never()).createPart(any(), any(), anyInt(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("a new part whose numbers overlap question numbers already used in the paper and skill fails with 409")
    void rejectsOverlapWithExistingPartNumbers() {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.countPartsByOrder(PAPER_ID, "LISTENING", 3)).thenReturn(0);
        when(repository.findExistingQuestionNumbers(PAPER_ID, "LISTENING")).thenReturn(List.of(4, 5));

        assertThatThrownBy(() -> service.addPart(
                PAPER_ID.toString(), listeningPart(3, listeningQuestions(5, 7)), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.PAPER_PART_CONFLICT);
                });

        verify(repository, never()).createPart(any(), any(), anyInt(), any());
        verify(repository, never()).createQuestion(any(), any(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("deleting a paper that already has learner sessions fails with 409 and never deletes")
    void refusesDeleteWhenSessionsExist() {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.countSessionsByPaperId(PAPER_ID)).thenReturn(2);

        assertThatThrownBy(() -> service.deletePaper(PAPER_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.PAPER_HAS_SESSIONS);
                });

        verify(repository, never()).deletePaper(any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("deleting an unused paper cascades through the repository and writes an audit row")
    void deletesUnusedPaper() {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.countSessionsByPaperId(PAPER_ID)).thenReturn(0);
        when(repository.deletePaper(PAPER_ID)).thenReturn(1);

        AdminPaperDeletedDto deleted = service.deletePaper(PAPER_ID.toString(), CLIENT_IP);

        assertThat(deleted.id()).isEqualTo(PAPER_ID.toString());
        verify(repository).deletePaper(PAPER_ID);
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AdminPaperService.ACTION_PAPER_DELETE);
    }

    @Test
    @DisplayName("getPaper returns parts with type distribution and stored answers")
    void returnsPaperDetailWithTypeDistribution() {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.findSkillSummaries(List.of(PAPER_ID))).thenReturn(List.of(
                new PaperSkillSummaryRow(PAPER_ID, PracticeSkill.LISTENING, 2, 1, 2400)));
        when(repository.findParts(PAPER_ID)).thenReturn(List.of(new PaperPartRow(
                PART_ID, PAPER_ID, PracticeSkill.LISTENING, 1, "Part 1", "Library enquiry",
                "B1", "Questions 1-2", null, "/audio/part1.mp3", 2400)));
        when(repository.findQuestions(PAPER_ID)).thenReturn(List.of(
                new PaperQuestionRow(UUID.randomUUID(), PART_ID, 1, 1, QuestionType.MULTIPLE_ANSWER,
                        "{\"prompt\":\"Q1\",\"options\":[\"A\",\"B\",\"C\"]}", "{\"values\":[\"A\",\"C\"]}", null),
                new PaperQuestionRow(UUID.randomUUID(), PART_ID, 2, 2, QuestionType.SINGLE_CHOICE,
                        CHOICE_CONTENT, CHOICE_ANSWER, "{\"text\":\"Because.\"}")));

        AdminPaperDataDto data = service.getPaper(PAPER_ID.toString(), CLIENT_IP);

        AdminPaperDetailDto paper = data.paper();
        assertThat(paper.questionCount()).isEqualTo(2);
        assertThat(paper.skills()).singleElement()
                .satisfies(skill -> assertThat(skill.durationSeconds()).isEqualTo(2400));
        assertThat(paper.parts()).singleElement().satisfies(part -> {
            assertThat(part.questionCount()).isEqualTo(2);
            assertThat(part.typeDistribution()).extracting("type", "count")
                    .containsExactly(
                            org.assertj.core.groups.Tuple.tuple("MULTIPLE_ANSWER", 1),
                            org.assertj.core.groups.Tuple.tuple("SINGLE_CHOICE", 1));
            assertThat(part.questions()).extracting("answer")
                    .containsExactly("{\"values\":[\"A\",\"C\"]}", CHOICE_ANSWER);
            assertThat(part.questions()).extracting("number").containsExactly(1, 2);
        });
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("a student token cannot call administrator paper endpoints")
    void rejectsStudentCaller() {
        authenticate(UserRole.STUDENT);

        assertThatThrownBy(() -> service.listPapers(null, null, null, null, null, null, CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        verifyNoInteractions(repository, auditLogRepository);
    }

    // --- helpers ---

    private void stubPaperForPart(int existingPartsAtOrder, List<Integer> existingNumbers) {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.countPartsByOrder(PAPER_ID, "LISTENING", 1)).thenReturn(existingPartsAtOrder);
        when(repository.countPartsByOrder(PAPER_ID, "LISTENING", 2)).thenReturn(0);
        when(repository.findExistingQuestionNumbers(PAPER_ID, "LISTENING")).thenReturn(existingNumbers);
    }

    private static ExamPaperRow paperRow() {
        return new ExamPaperRow(
                PAPER_ID, "Cambridge 18 Test 1", ExamModule.ACADEMIC, PaperLicenseStatus.INTERNAL,
                null, null, Instant.parse("2026-12-24T08:00:00Z"));
    }

    private static CreateAdminPaperPartRequest listeningPart(
            int partOrder, List<CreateAdminPaperQuestionRequest> questions) {
        return new CreateAdminPaperPartRequest(
                "LISTENING", partOrder, "Part " + partOrder, "Library enquiry", "B1",
                "Questions 1-10", null, "/audio/part1.mp3", 2400, questions);
    }

    private static CreateAdminPaperPartRequest partWithQuestions(
            int partOrder, List<CreateAdminPaperQuestionRequest> questions) {
        return new CreateAdminPaperPartRequest(
                "LISTENING", partOrder, "Part " + partOrder, "Library enquiry", "B1",
                "Questions", null, null, 2400, questions);
    }

    private static List<CreateAdminPaperQuestionRequest> listeningQuestions(int from, int to) {
        List<CreateAdminPaperQuestionRequest> questions = new ArrayList<>();
        for (int number = from; number <= to; number++) {
            questions.add(choiceQuestion(number));
        }
        return questions;
    }

    private static CreateAdminPaperQuestionRequest choiceQuestion(int number) {
        return new CreateAdminPaperQuestionRequest(
                number, "SINGLE_CHOICE", CHOICE_CONTENT, CHOICE_ANSWER, "{\"text\":\"Because.\"}");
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
