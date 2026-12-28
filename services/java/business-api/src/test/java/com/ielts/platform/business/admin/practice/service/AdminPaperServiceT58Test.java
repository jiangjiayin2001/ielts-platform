package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetWriteRow;
import com.ielts.platform.business.admin.practice.dto.AdminPaperImportResultDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPackageDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminPaperPartQuestionsAddedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionBody;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionCreatedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.BankQuestionSelectionRequest;
import com.ielts.platform.business.admin.practice.dto.ExtractQuestionResultDto;
import com.ielts.platform.business.admin.practice.repository.AdminPaperRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionAnswer;
import com.ielts.platform.business.practice.domain.QuestionContent;
import com.ielts.platform.business.practice.domain.QuestionExplanation;
import com.ielts.platform.business.practice.domain.QuestionType;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.http.HttpStatus;
import org.springframework.security.core.authority.SimpleGrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.databind.ObjectMapper;

import java.lang.reflect.Method;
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
import static org.mockito.Mockito.doNothing;
import static org.mockito.Mockito.doThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/** T58 unit tests for paper question CRUD, bank assembly, extraction and package import/export. */
class AdminPaperServiceT58Test {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID PAPER_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID PART_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID PART_ID_TWO = UUID.fromString("33333333-3333-4333-8333-333333333334");
    private static final UUID PART_ID_THREE = UUID.fromString("33333333-3333-4333-8333-333333333335");
    private static final UUID BANK_SET_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final String CLIENT_IP = "203.0.113.88";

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
    @DisplayName("adding a single question without number appends it to the end of the part")
    void addQuestionWithoutNumberAppendsLast() {
        stubPaperWithPart(List.of(
                row(UUID.randomUUID(), PART_ID, 1, 1),
                row(UUID.randomUUID(), PART_ID, 2, 2)));

        AdminQuestionCreatedDto created = service.addQuestion(
                PAPER_ID.toString(), PART_ID.toString(), singleChoiceBody(null), CLIENT_IP);

        assertThat(created.number()).isEqualTo(3);
        assertThat(created.seq()).isEqualTo(3);
        assertThat(created.type()).isEqualTo("SINGLE_CHOICE");
        assertThat(created.answer().value()).isEqualTo("A");
        ArgumentCaptor<PaperQuestionRow> captor = ArgumentCaptor.forClass(PaperQuestionRow.class);
        verify(repository).createQuestion(eq(PART_ID), captor.capture(), any(Instant.class));
        assertThat(captor.getValue().number()).isEqualTo(3);
        assertThat(captor.getValue().seq()).isEqualTo(3);
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action())
                .isEqualTo(AdminPaperService.ACTION_PAPER_QUESTION_CREATE);
    }

    @Test
    @DisplayName("adding a single question with a duplicate number fails with 400 PAPER_QUESTION_NUMBER_DUPLICATED")
    void addQuestionRejectsDuplicateNumber() {
        stubPaperWithPart(List.of(row(UUID.randomUUID(), PART_ID, 1, 1)));

        assertThatThrownBy(() -> service.addQuestion(
                PAPER_ID.toString(), PART_ID.toString(), singleChoiceBody(1), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(adminEx.code())
                            .isEqualTo(AdminPracticeErrorCodes.PAPER_QUESTION_NUMBER_DUPLICATED);
                });
        verify(repository, never()).createQuestion(any(), any(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("editing a question updates payload and keeps number/seq when not supplied")
    void updateQuestionKeepsPosition() {
        UUID questionId = UUID.randomUUID();
        stubPaperWithPart(List.of(row(questionId, PART_ID, 2, 2)));

        AdminQuestionCreatedDto updated = service.updateQuestion(
                PAPER_ID.toString(),
                PART_ID.toString(),
                questionId.toString(),
                new AdminQuestionBody(
                        null,
                        "SINGLE_CHOICE",
                        new QuestionContent("Updated prompt?", List.of("A", "B"), null, null, List.of()),
                        new QuestionAnswer("B"),
                        new QuestionExplanation("Updated reason.")),
                CLIENT_IP);

        assertThat(updated.number()).isEqualTo(2);
        assertThat(updated.seq()).isEqualTo(2);
        assertThat(updated.content().prompt()).isEqualTo("Updated prompt?");
        assertThat(updated.answer().value()).isEqualTo("B");
        verify(repository).updatePartQuestion(
                eq(PART_ID),
                eq(questionId),
                eq(2),
                eq(2),
                eq(QuestionType.SINGLE_CHOICE),
                any(String.class),
                any(String.class),
                any(String.class));
    }

    @Test
    @DisplayName("editing a question to an occupied number fails with 400 PAPER_QUESTION_NUMBER_DUPLICATED")
    void updateQuestionRejectsDuplicateNumber() {
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        stubPaperWithPart(List.of(
                row(q1, PART_ID, 1, 1),
                row(q2, PART_ID, 2, 2)));

        assertThatThrownBy(() -> service.updateQuestion(
                PAPER_ID.toString(),
                PART_ID.toString(),
                q2.toString(),
                new AdminQuestionBody(
                        1,
                        "SINGLE_CHOICE",
                        new QuestionContent("Question?", List.of("Alpha", "Beta"), null, null, List.of()),
                        new QuestionAnswer("A"),
                        new QuestionExplanation("Because.")),
                CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(adminEx.code())
                            .isEqualTo(AdminPracticeErrorCodes.PAPER_QUESTION_NUMBER_DUPLICATED);
                });
        verify(repository, never()).updatePartQuestion(
                any(), any(), any(), anyInt(), any(), any(), any(), any());
        verifyNoInteractions(auditLogRepository);
    }

    @Test
    @DisplayName("deleting a question renumbers the remaining questions to 1..n")
    void deleteQuestionRenumbersRemaining() {
        UUID q1 = UUID.randomUUID();
        UUID q2 = UUID.randomUUID();
        UUID q3 = UUID.randomUUID();
        stubPaperWithPart(List.of(
                row(q1, PART_ID, 1, 1),
                row(q2, PART_ID, 2, 2),
                row(q3, PART_ID, 3, 3)));

        AdminQuestionDeletedDto deleted = service.deleteQuestion(
                PAPER_ID.toString(), PART_ID.toString(), q1.toString(), CLIENT_IP);

        assertThat(deleted.deleted()).isTrue();
        verify(repository).deletePartQuestion(PART_ID, q1);
        verify(repository).updatePartQuestionPosition(PART_ID, q2, 1, 1);
        verify(repository).updatePartQuestionPosition(PART_ID, q3, 2, 2);
        verify(repository, times(2)).updatePartQuestionPosition(any(), any(), anyInt(), anyInt());
    }

    @Test
    @DisplayName("from-bank copies three questions in order, appends numbers and suffixes conflicting groupKey")
    void addQuestionsFromBankCopiesInOrder() {
        stubPaperWithPart(List.of(row(
                UUID.randomUUID(),
                PART_ID,
                1,
                1,
                "{\"prompt\":\"Existing\",\"options\":[\"A\",\"B\"],\"groupKey\":\"g1\"}",
                "{\"value\":\"A\"}",
                null)));
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        UUID s3 = UUID.randomUUID();
        when(repository.findBankQuestions(List.of(s1, s2, s3))).thenReturn(List.of(
                bankRow(s2, "g2"), bankRow(s3, null), bankRow(s1, "g1")));

        AdminPaperPartQuestionsAddedDto result = service.addQuestionsFromBank(
                PAPER_ID.toString(),
                PART_ID.toString(),
                new BankQuestionSelectionRequest(BANK_SET_ID.toString(),
                        List.of(s1.toString(), s2.toString(), s3.toString())),
                CLIENT_IP);

        assertThat(result.added()).isEqualTo(3);
        assertThat(result.part().questionCount()).isEqualTo(4);
        assertThat(result.part().questions()).extracting(q -> q.number()).containsExactly(1, 2, 3, 4);
        ArgumentCaptor<PaperQuestionRow> captor = ArgumentCaptor.forClass(PaperQuestionRow.class);
        verify(repository, times(3)).createQuestion(eq(PART_ID), captor.capture(), any(Instant.class));
        List<PaperQuestionRow> created = captor.getAllValues();
        assertThat(created).extracting(PaperQuestionRow::number).containsExactly(2, 3, 4);
        assertThat(created).extracting(PaperQuestionRow::seq).containsExactly(2, 3, 4);
        assertThat(created.get(0).contentJson()).contains("\"groupKey\":\"g1-copy\"");
        assertThat(created.get(1).contentJson()).contains("\"groupKey\":\"g2\"");
        assertThat(created.get(2).contentJson()).doesNotContain("g1");
    }

    @Test
    @DisplayName("from-bank never modifies or deletes the source bank questions")
    void addQuestionsFromBankLeavesSourceUntouched() {
        stubPaperWithPart(List.of());
        UUID s1 = UUID.randomUUID();
        UUID s2 = UUID.randomUUID();
        when(repository.findBankQuestions(List.of(s1, s2))).thenReturn(List.of(
                bankRow(s1, null), bankRow(s2, null)));

        AdminPaperPartQuestionsAddedDto result = service.addQuestionsFromBank(
                PAPER_ID.toString(),
                PART_ID.toString(),
                new BankQuestionSelectionRequest(null, List.of(s1.toString(), s2.toString())),
                CLIENT_IP);

        assertThat(result.added()).isEqualTo(2);
        ArgumentCaptor<PaperQuestionRow> captor = ArgumentCaptor.forClass(PaperQuestionRow.class);
        verify(repository, times(2)).createQuestion(eq(PART_ID), captor.capture(), any(Instant.class));
        assertThat(captor.getAllValues()).allSatisfy(row ->
                assertThat(row.questionSetId()).isEqualTo(PART_ID));
        verify(repository, never()).updatePartQuestion(
                any(), any(), any(), anyInt(), any(), any(), any(), any());
        verify(repository, never()).deletePartQuestion(any(), any());
        verify(repository, never()).updatePartQuestionPosition(any(), any(), anyInt(), anyInt());
        verify(repository, never()).deletePart(any(), any());
        verify(auditLogRepository).record(any(AuditEntry.class));
    }

    @Test
    @DisplayName("extracting a paper question creates a standalone set with one question numbered 1")
    void extractQuestionCreatesStandaloneSet() {
        UUID targetId = UUID.randomUUID();
        stubPaperWithPart(List.of(
                row(UUID.randomUUID(), PART_ID, 1, 1),
                row(targetId, PART_ID, 2, 2)));

        ExtractQuestionResultDto result = service.extractQuestion(
                PAPER_ID.toString(), PART_ID.toString(), targetId.toString(), CLIENT_IP);

        ArgumentCaptor<AdminQuestionSetWriteRow> setCaptor =
                ArgumentCaptor.forClass(AdminQuestionSetWriteRow.class);
        verify(repository).createStandaloneQuestionSet(setCaptor.capture());
        AdminQuestionSetWriteRow setRow = setCaptor.getValue();
        assertThat(setRow.title()).isEqualTo("Library enquiry · 第 2 题");
        assertThat(setRow.skill()).isEqualTo(PracticeSkill.LISTENING);
        assertThat(setRow.audioUrl()).isEqualTo("/media/p1.mp3");
        assertThat(result.questionSetId()).isEqualTo(setRow.id().toString());
        assertThat(result.title()).isEqualTo(setRow.title());
        ArgumentCaptor<PaperQuestionRow> questionCaptor = ArgumentCaptor.forClass(PaperQuestionRow.class);
        verify(repository).createQuestion(eq(setRow.id()), questionCaptor.capture(), any(Instant.class));
        PaperQuestionRow copied = questionCaptor.getValue();
        assertThat(copied.number()).isEqualTo(1);
        assertThat(copied.seq()).isEqualTo(1);
        assertThat(copied.questionSetId()).isEqualTo(setRow.id());
        assertThat(copied.type()).isEqualTo(QuestionType.SINGLE_CHOICE);
    }

    @Test
    @DisplayName("deleting a part compacts the remaining partOrder values of the same skill")
    void deletePartCompactsPartOrders() {
        List<PaperPartRow> parts = List.of(
                part(PART_ID, 1, "Part 1"),
                part(PART_ID_TWO, 2, "Part 2"),
                part(PART_ID_THREE, 3, "Part 3"));
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.findParts(PAPER_ID)).thenReturn(parts);
        when(repository.deletePart(PAPER_ID, PART_ID)).thenReturn(1);

        AdminPaperPartDeletedDto result = service.deletePart(
                PAPER_ID.toString(), PART_ID.toString(), CLIENT_IP);

        assertThat(result.deleted()).isTrue();
        assertThat(result.partId()).isEqualTo(PART_ID.toString());
        verify(repository).deletePart(PAPER_ID, PART_ID);
        verify(repository).compactPartOrdersAfterDelete(PAPER_ID, "LISTENING", 1, 3);
    }

    @Test
    @DisplayName("dryRun=true never writes and returns accurate summary counters")
    void dryRunDoesNotWriteAndReturnsSummary() {
        AdminPaperPackageDto pkg = validPackage();

        AdminPaperImportResultDto result = service.importPaper(pkg, true, CLIENT_IP);

        assertThat(result.valid()).isTrue();
        assertThat(result.errors()).isEmpty();
        assertThat(result.warnings()).isEmpty();
        assertThat(result.summary().parts()).isEqualTo(1);
        assertThat(result.summary().questions()).isEqualTo(2);
        assertThat(result.summary().bySkill()).containsEntry("LISTENING", 2);
        assertThat(result.summary().byType())
                .containsEntry("COMPLETION", 1)
                .containsEntry("SINGLE_CHOICE", 1);
        verifyNoInteractions(repository, auditLogRepository);
    }

    @Test
    @DisplayName("dryRun=true reports path-qualified Chinese errors and missing-explanation warnings")
    void dryRunReportsPathErrorsAndWarnings() {
        AdminPaperPackageDto pkg = new AdminPaperPackageDto(
                1,
                new AdminPaperPackageDto.Paper(
                        "Invalid package", "ACADEMIC", "CAMBRIDGE", "C20-T1", "MEDIUM", null),
                List.of(new AdminPaperPackageDto.Part(
                        "LISTENING",
                        1,
                        "Part 1",
                        "Part A",
                        "B1",
                        null,
                        null,
                        null,
                        600,
                        List.of(new AdminQuestionBody(
                                1,
                                "COMPLETION",
                                completionContent(2, "One: ____ Two: ____"),
                                new QuestionAnswer(null, List.of("only-one")),
                                null)))));

        AdminPaperImportResultDto result = service.importPaper(pkg, true, CLIENT_IP);

        assertThat(result.valid()).isFalse();
        assertThat(result.errors()).anySatisfy(error -> assertThat(error)
                .isEqualTo("parts[0].questions[0].answer: 填空题答案数量必须等于空格数"));
        assertThat(result.warnings()).contains("Part 1 第 1 题没有解析");
        verifyNoInteractions(repository, auditLogRepository);
    }

    @Test
    @DisplayName("dryRun=false writes one paper, its parts and questions inside one transaction")
    void importCommitWritesPaperPartsAndQuestions() {
        AdminPaperImportResultDto result = service.importPaper(validPackage(), false, CLIENT_IP);

        ArgumentCaptor<ExamPaperRow> paperCaptor = ArgumentCaptor.forClass(ExamPaperRow.class);
        verify(repository).createPaper(paperCaptor.capture());
        ExamPaperRow paper = paperCaptor.getValue();
        assertThat(paper.title()).isEqualTo("Cambridge 20 Test 1");
        assertThat(paper.module()).isEqualTo(ExamModule.ACADEMIC);
        assertThat(paper.licenseStatus()).isEqualTo(PaperLicenseStatus.UNRATED);
        assertThat(paper.sourceLabel()).isEqualTo("CAMBRIDGE · C20-T1");
        assertThat(paper.description()).isEqualTo("自编示例包");
        verify(repository).createPart(any(PaperPartRow.class), eq("UNRATED"), eq(1), any(Instant.class));
        verify(repository, times(2)).createQuestion(any(), any(), any(Instant.class));
        assertThat(result.paperId()).isEqualTo(paper.id().toString());
        assertThat(result.parts()).isEqualTo(1);
        assertThat(result.questions()).isEqualTo(2);
        ArgumentCaptor<AuditEntry> auditCaptor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(auditCaptor.capture());
        assertThat(auditCaptor.getValue().action()).isEqualTo(AdminPaperService.ACTION_PAPER_IMPORT);
    }

    @Test
    @DisplayName("a mid-import write failure propagates and the import method is transactional")
    void importCommitFailureRollsBack() throws Exception {
        doNothing()
                .doThrow(new IllegalStateException("database down"))
                .when(repository).createQuestion(any(), any(), any());

        assertThatThrownBy(() -> service.importPaper(validPackage(), false, CLIENT_IP))
                .isInstanceOf(IllegalStateException.class);
        verify(repository).createPaper(any());
        verify(repository).createPart(any(), eq("UNRATED"), eq(1), any(Instant.class));
        verify(repository, times(2)).createQuestion(any(), any(), any());
        verifyNoInteractions(auditLogRepository);
        Method method = AdminPaperService.class.getMethod(
                "importPaper", AdminPaperPackageDto.class, boolean.class, String.class);
        assertThat(method.isAnnotationPresent(Transactional.class)).isTrue();
    }

    @Test
    @DisplayName("export produces a formatVersion 1 package that round-trips through dryRun import")
    void exportRoundTripsThroughDryRunImport() {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.findParts(PAPER_ID)).thenReturn(List.of(part(PART_ID, 1, "Library enquiry")));
        when(repository.findQuestions(PAPER_ID)).thenReturn(List.of(
                row(
                        UUID.randomUUID(),
                        PART_ID,
                        1,
                        1,
                        "{\"prompt\":\"Where?\",\"options\":[\"Alpha\",\"Beta\"]}",
                        "{\"value\":\"A\"}",
                        "{\"text\":\"Because.\"}"),
                new PaperQuestionRow(
                        UUID.randomUUID(),
                        PART_ID,
                        2,
                        2,
                        QuestionType.COMPLETION,
                        "{\"prompt\":\"Name: ____\",\"blankCount\":1}",
                        "{\"values\":[\"Hall\"]}",
                        "{\"text\":\"Audio says Hall.\"}")));

        AdminPaperPackageDto exported = service.exportPaper(PAPER_ID.toString(), CLIENT_IP);

        assertThat(exported.formatVersion()).isEqualTo(1);
        assertThat(exported.paper().title()).isEqualTo("Test Paper");
        assertThat(exported.paper().module()).isEqualTo("ACADEMIC");
        assertThat(exported.paper().source()).isEqualTo("CAMBRIDGE");
        assertThat(exported.paper().sourceRef()).isEqualTo("C20-T1");
        assertThat(exported.paper().difficulty()).isNull();
        assertThat(exported.paper().description()).isEqualTo("desc");
        assertThat(exported.parts()).singleElement().satisfies(part -> {
            assertThat(part.skill()).isEqualTo("LISTENING");
            assertThat(part.audioUrl()).isEqualTo("/media/p1.mp3");
            assertThat(part.questions()).hasSize(2);
            assertThat(part.questions().get(0).number()).isEqualTo(1);
            assertThat(part.questions().get(1).type()).isEqualTo("COMPLETION");
        });

        AdminPaperImportResultDto dryRun = service.importPaper(exported, true, CLIENT_IP);
        assertThat(dryRun.valid()).isTrue();
        assertThat(dryRun.errors()).isEmpty();
        assertThat(dryRun.summary().questions()).isEqualTo(2);
    }

    // --- helpers ---

    private void stubPaperWithPart(List<PaperQuestionRow> questions) {
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paperRow()));
        when(repository.findParts(PAPER_ID)).thenReturn(List.of(part(PART_ID, 1, "Library enquiry")));
        when(repository.findQuestions(PAPER_ID)).thenReturn(questions);
    }

    private static ExamPaperRow paperRow() {
        return new ExamPaperRow(
                PAPER_ID,
                "Test Paper",
                ExamModule.ACADEMIC,
                PaperLicenseStatus.INTERNAL,
                "desc",
                "CAMBRIDGE · C20-T1",
                Instant.parse("2026-12-24T08:00:00Z"));
    }

    private static PaperPartRow part(UUID id, int order, String title) {
        return new PaperPartRow(
                id,
                PAPER_ID,
                PracticeSkill.LISTENING,
                order,
                "Part " + order,
                title,
                "B1",
                "Questions",
                null,
                "/media/p1.mp3",
                600);
    }

    private static PaperQuestionRow row(UUID id, UUID partId, int number, int seq) {
        return row(
                id,
                partId,
                number,
                seq,
                "{\"prompt\":\"Question?\",\"options\":[\"Alpha\",\"Beta\"]}",
                "{\"value\":\"A\"}",
                "{\"text\":\"Because.\"}");
    }

    private static PaperQuestionRow row(
            UUID id,
            UUID partId,
            int number,
            int seq,
            String contentJson,
            String answerJson,
            String explanationJson
    ) {
        return new PaperQuestionRow(
                id,
                partId,
                number,
                seq,
                QuestionType.SINGLE_CHOICE,
                contentJson,
                answerJson,
                explanationJson);
    }

    private static PaperQuestionRow bankRow(UUID id, String groupKey) {
        String content = groupKey == null
                ? "{\"prompt\":\"Bank question\",\"options\":[\"Alpha\",\"Beta\"]}"
                : "{\"prompt\":\"Bank question\",\"options\":[\"Alpha\",\"Beta\"],\"groupKey\":\"" + groupKey + "\"}";
        return new PaperQuestionRow(
                id,
                BANK_SET_ID,
                1,
                1,
                QuestionType.SINGLE_CHOICE,
                content,
                "{\"value\":\"A\"}",
                null);
    }

    private static QuestionContent completionContent(int blankCount, String prompt) {
        return new QuestionContent(
                prompt,
                List.of(),
                null,
                null,
                List.of(),
                null,
                null,
                null,
                null,
                null,
                null,
                List.of(),
                blankCount);
    }

    private static AdminQuestionBody singleChoiceBody(Integer number) {
        return new AdminQuestionBody(
                number,
                "SINGLE_CHOICE",
                new QuestionContent("Question?", List.of("Alpha", "Beta"), null, null, List.of()),
                new QuestionAnswer("A"),
                new QuestionExplanation("Because."));
    }

    private static AdminPaperPackageDto validPackage() {
        List<AdminQuestionBody> questions = new ArrayList<>();
        questions.add(new AdminQuestionBody(
                1,
                "COMPLETION",
                completionContent(1, "Name of course: ____"),
                new QuestionAnswer(null, List.of("Hall")),
                new QuestionExplanation("音频里说的是 Hall Building。")));
        questions.add(new AdminQuestionBody(
                2,
                "SINGLE_CHOICE",
                new QuestionContent("Where?", List.of("Alpha", "Beta"), null, null, List.of()),
                new QuestionAnswer("A"),
                new QuestionExplanation("Because.")));
        return new AdminPaperPackageDto(
                1,
                new AdminPaperPackageDto.Paper(
                        "Cambridge 20 Test 1",
                        "ACADEMIC",
                        "CAMBRIDGE",
                        "C20-T1",
                        "MEDIUM",
                        "自编示例包"),
                List.of(new AdminPaperPackageDto.Part(
                        "LISTENING",
                        1,
                        "Part 1",
                        "Booking a course",
                        "B1",
                        "Questions 1-2",
                        null,
                        "/media/p1.mp3",
                        600,
                        questions)));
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
