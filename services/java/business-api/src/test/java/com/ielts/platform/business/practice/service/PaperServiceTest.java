package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeErrorCodes;
import com.ielts.platform.business.practice.domain.PracticeException;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.dto.PaperAnswerInput;
import com.ielts.platform.business.practice.dto.PaperListDataDto;
import com.ielts.platform.business.practice.dto.PaperResultDataDto;
import com.ielts.platform.business.practice.dto.PaperResultPartDto;
import com.ielts.platform.business.practice.dto.PaperResultQuestionDto;
import com.ielts.platform.business.practice.dto.PaperSessionDataDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersDataDto;
import com.ielts.platform.business.practice.dto.SavePaperAnswersRequest;
import com.ielts.platform.business.practice.dto.StartPaperSessionRequest;
import com.ielts.platform.business.practice.repository.PaperRepository;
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
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service rules of whole-paper mock exams (T30): paper list, idempotent session start, draft
 * auto-save, 20-question grading, per-part result grouping and the ADR 0004 conditional-submit
 * branches. Persistence is mocked; SQL lives in {@code mappers/practice/PaperMapper.xml}.
 */
class PaperServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID PAPER_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID PART_ONE_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID PART_TWO_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");

    private PaperRepository repository;
    private PaperService service;

    @BeforeEach
    void setUp() {
        repository = mock(PaperRepository.class);
        service = new PaperService(repository, new ObjectMapper());
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("listPapers maps each paper's skills with default durations when parts set none")
    void listsPapersWithSkills() {
        when(repository.findPapersWithParts()).thenReturn(List.of(paper()));
        when(repository.findSkillSummaries(List.of(PAPER_ID))).thenReturn(List.of(
                new PaperSkillSummaryRow(PAPER_ID, PracticeSkill.LISTENING, 20, 2, null)));

        PaperListDataDto data = service.listPapers();

        assertThat(data.items()).singleElement().satisfies(item -> {
            assertThat(item.id()).isEqualTo(PAPER_ID.toString());
            assertThat(item.title()).isEqualTo("Cambridge 18 Test 1");
            assertThat(item.module()).isEqualTo("ACADEMIC");
            assertThat(item.skills()).hasSize(4);
            assertThat(item.skills()).extracting(skill -> skill.skill())
                    .containsExactly("LISTENING", "READING", "WRITING", "SPEAKING");
            assertThat(item.skills().get(0)).satisfies(skill -> {
                assertThat(skill.skill()).isEqualTo("LISTENING");
                assertThat(skill.questionCount()).isEqualTo(20);
                assertThat(skill.partCount()).isEqualTo(2);
                assertThat(skill.durationSeconds()).isEqualTo(2400);
                assertThat(skill.attempts()).isZero();
                assertThat(skill.lastResult()).isNull();
                assertThat(skill.inProgressSessionId()).isNull();
            });
            assertThat(item.skills().get(1)).satisfies(skill -> {
                assertThat(skill.questionCount()).isZero();
                assertThat(skill.partCount()).isZero();
                assertThat(skill.durationSeconds()).isEqualTo(3600);
            });
        });
    }

    @Test
    @DisplayName("listPapers exposes the paper sourceLabel when one is recorded")
    void listPapersExposesSourceLabel() {
        when(repository.findPapersWithParts()).thenReturn(List.of(paper()));
        when(repository.findSkillSummaries(List.of(PAPER_ID))).thenReturn(List.of());

        PaperListDataDto data = service.listPapers();

        assertThat(data.items()).singleElement()
                .satisfies(item -> assertThat(item.sourceLabel()).isEqualTo("自编模拟卷 1"));
    }

    @Test
    @DisplayName("whole-paper flow: start two parts, read session, save drafts, submit and group result")
    void wholePaperFlowGradesTwentyQuestionsByPart() {
        List<PaperPartRow> parts = parts();
        List<PaperQuestionRow> questions = questions();
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paper()));
        when(repository.findQuestions(PAPER_ID, "LISTENING")).thenReturn(questions);
        when(repository.findParts(PAPER_ID, "LISTENING")).thenReturn(parts);
        when(repository.findInProgressSession(STUDENT_ID, PAPER_ID, "LISTENING"))
                .thenReturn(Optional.empty());
        when(repository.findMaxPartDuration(PAPER_ID, "LISTENING")).thenReturn(null);

        PaperSessionDataDto started = service.startSession(
                PAPER_ID.toString(), new StartPaperSessionRequest("LISTENING"));

        ArgumentCaptor<PracticeSessionRow> sessionCaptor = ArgumentCaptor.forClass(PracticeSessionRow.class);
        verify(repository).createSession(sessionCaptor.capture());
        PracticeSessionRow created = sessionCaptor.getValue();
        assertThat(created.userId()).isEqualTo(STUDENT_ID);
        assertThat(created.questionSetId()).isNull();
        assertThat(created.paperId()).isEqualTo(PAPER_ID);
        assertThat(created.skill()).isEqualTo("LISTENING");
        assertThat(created.status()).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        assertThat(created.totalQuestions()).isEqualTo(20);
        assertThat(created.timeLimitSeconds()).isEqualTo(2400);
        assertThat(started.sessionId()).isEqualTo(created.id().toString());
        assertThat(started.parts()).hasSize(2);
        assertThat(started.parts().get(0).questions())
                .extracting(q -> q.number())
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(started.parts().get(1).questions())
                .extracting(q -> q.number())
                .containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19, 20);

        UUID sessionId = created.id();
        PracticeSessionRow activeSession = new PracticeSessionRow(
                sessionId, STUDENT_ID, null, PracticeSessionStatus.IN_PROGRESS,
                20, null, null, Instant.now().minusSeconds(300), null,
                PAPER_ID, "LISTENING", 2400);
        when(repository.findSession(sessionId, STUDENT_ID)).thenReturn(Optional.of(activeSession));
        when(repository.findParts(PAPER_ID, "LISTENING")).thenReturn(parts);
        when(repository.findAnswers(sessionId)).thenReturn(List.of(
                new PracticeAnswerRow(UUID.randomUUID(), sessionId, questions.get(0).id(),
                        "{\"value\":\"A\"}", null, Instant.now())));

        PaperSessionDataDto loaded = service.getSession(sessionId.toString());

        assertThat(loaded.paperTitle()).isEqualTo("Cambridge 18 Test 1");
        assertThat(loaded.timeLimitSeconds()).isEqualTo(2400);
        assertThat(loaded.answers()).singleElement().satisfies(answer -> {
            assertThat(answer.questionId()).isEqualTo(questions.get(0).id().toString());
            assertThat(answer.number()).isEqualTo(1);
            assertThat(answer.value()).isEqualTo("A");
            assertThat(answer.values()).isNull();
        });

        SavePaperAnswersDataDto saved = service.saveDraftAnswers(sessionId.toString(),
                new SavePaperAnswersRequest(List.of(
                        new PaperAnswerInput(1, "A", null),
                        new PaperAnswerInput(11, null, List.of("B")))));

        assertThat(saved.savedCount()).isEqualTo(2);
        ArgumentCaptor<String> answerJsonCaptor = ArgumentCaptor.forClass(String.class);
        verify(repository, times(2)).upsertAnswer(
                eq(sessionId), any(UUID.class), answerJsonCaptor.capture(), isNull(), any(Instant.class));
        assertThat(answerJsonCaptor.getAllValues()).anySatisfy(json ->
                assertThat(json).contains("\"value\":\"A\""));
        assertThat(answerJsonCaptor.getAllValues()).anySatisfy(json ->
                assertThat(json).contains("\"values\":[\"B\"]"));

        List<PracticeAnswerRow> persistedDrafts = draftRows(sessionId, questions);
        when(repository.findAnswers(sessionId)).thenReturn(persistedDrafts);
        when(repository.markSubmitted(eq(sessionId), eq(STUDENT_ID), eq(15), anyInt(), any(Instant.class)))
                .thenReturn(1);

        PaperResultDataDto result = service.submitSession(sessionId.toString(), null);

        assertThat(result.sessionId()).isEqualTo(sessionId.toString());
        assertThat(result.skill()).isEqualTo("LISTENING");
        assertThat(result.totalQuestions()).isEqualTo(20);
        assertThat(result.gradableCount()).isEqualTo(20);
        assertThat(result.correctCount()).isEqualTo(15);
        assertThat(result.scorePercent()).isEqualTo(75);
        assertThat(result.estimatedBand()).isEqualTo(7.0);
        assertThat(result.elapsedSeconds()).isBetween(299, 305);
        assertThat(result.parts()).hasSize(2);
        PaperResultPartDto partOne = result.parts().get(0);
        assertThat(partOne.partLabel()).isEqualTo("Part 1");
        assertThat(partOne.questions()).extracting(PaperResultQuestionDto::number)
                .containsExactly(1, 2, 3, 4, 5, 6, 7, 8, 9, 10);
        assertThat(partOne.questions()).allSatisfy(question -> {
            assertThat(question.correct()).isTrue();
            assertThat(question.gradable()).isTrue();
            assertThat(question.yourAnswer()).isEqualTo("A");
            assertThat(question.correctAnswer()).isEqualTo("A");
            assertThat(question.explanation()).isEqualTo("Because.");
        });
        PaperResultPartDto partTwo = result.parts().get(1);
        assertThat(partTwo.partLabel()).isEqualTo("Part 2");
        assertThat(partTwo.questions()).extracting(PaperResultQuestionDto::number)
                .containsExactly(11, 12, 13, 14, 15, 16, 17, 18, 19, 20);
        assertThat(partTwo.questions().subList(0, 5))
                .allSatisfy(question -> assertThat(question.correct()).isTrue());
        assertThat(partTwo.questions().subList(5, 10))
                .allSatisfy(question -> {
                    assertThat(question.correct()).isFalse();
                    assertThat(question.yourAnswer()).isEqualTo("A");
                    assertThat(question.correctAnswer()).isEqualTo("B");
                });
        verify(repository).markSubmitted(eq(sessionId), eq(STUDENT_ID), eq(15), anyInt(), any(Instant.class));
    }

    @Test
    @DisplayName("startSession reuses the learner's existing IN_PROGRESS session for the same paper+skill")
    void startSessionIsIdempotent() {
        UUID existingId = UUID.fromString("55555555-5555-4555-8555-555555555555");
        PracticeSessionRow existing = new PracticeSessionRow(
                existingId, STUDENT_ID, null, PracticeSessionStatus.IN_PROGRESS,
                20, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 1800);
        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paper()));
        when(repository.findQuestions(PAPER_ID, "LISTENING")).thenReturn(questions());
        when(repository.findInProgressSession(STUDENT_ID, PAPER_ID, "LISTENING"))
                .thenReturn(Optional.of(existing));
        when(repository.findParts(PAPER_ID, "LISTENING")).thenReturn(parts());
        when(repository.findAnswers(existingId)).thenReturn(List.of());

        PaperSessionDataDto data = service.startSession(
                PAPER_ID.toString(), new StartPaperSessionRequest("LISTENING"));

        assertThat(data.sessionId()).isEqualTo(existingId.toString());
        assertThat(data.timeLimitSeconds()).isEqualTo(1800);
        verify(repository, never()).createSession(any());
    }

    @Test
    @DisplayName("saving drafts after submit reports 409 PRACTICE_SESSION_ALREADY_SUBMITTED")
    void rejectsDraftSaveAfterSubmit() {
        UUID sessionId = UUID.fromString("66666666-6666-4666-8666-666666666666");
        when(repository.findSession(sessionId, STUDENT_ID)).thenReturn(Optional.of(new PracticeSessionRow(
                sessionId, STUDENT_ID, null, PracticeSessionStatus.SUBMITTED,
                20, 15, 300, Instant.parse("2026-12-24T08:00:00Z"),
                Instant.parse("2026-12-24T08:05:00Z"), PAPER_ID, "LISTENING", 2400)));

        assertThatThrownBy(() -> service.saveDraftAnswers(sessionId.toString(),
                new SavePaperAnswersRequest(List.of(new PaperAnswerInput(1, "A", null)))))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.SESSION_ALREADY_SUBMITTED));
        verify(repository, never()).upsertAnswer(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("reading the result before submit reports 409 PRACTICE_SESSION_NOT_SUBMITTED")
    void rejectsResultBeforeSubmit() {
        UUID sessionId = UUID.fromString("77777777-7777-4777-8777-777777777777");
        when(repository.findSession(sessionId, STUDENT_ID)).thenReturn(Optional.of(new PracticeSessionRow(
                sessionId, STUDENT_ID, null, PracticeSessionStatus.IN_PROGRESS,
                20, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400)));

        assertThatThrownBy(() -> service.getResult(sessionId.toString()))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.SESSION_NOT_SUBMITTED));
    }

    @Test
    @DisplayName("a foreign or legacy standalone session is hidden as 404 PRACTICE_SESSION_NOT_FOUND")
    void hidesForeignAndStandaloneSessions() {
        UUID foreignId = UUID.fromString("88888888-8888-4888-8888-888888888888");
        UUID legacyId = UUID.fromString("99999999-9999-4999-8999-999999999999");
        when(repository.findSession(foreignId, STUDENT_ID)).thenReturn(Optional.empty());
        when(repository.findSession(legacyId, STUDENT_ID)).thenReturn(Optional.of(new PracticeSessionRow(
                legacyId, STUDENT_ID, UUID.randomUUID(), PracticeSessionStatus.IN_PROGRESS,
                2, null, null, Instant.parse("2026-12-24T08:00:00Z"), null)));

        assertThatThrownBy(() -> service.getSession(foreignId.toString()))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.SESSION_NOT_FOUND));
        assertThatThrownBy(() -> service.getSession(legacyId.toString()))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.SESSION_NOT_FOUND));
    }

    @Test
    @DisplayName("a submit that loses the conditional UPDATE reports 409 and writes no answer rows")
    void duplicateSubmitReportsConflict() {
        UUID sessionId = UUID.fromString("aaaaaaaa-aaaa-4aaa-8aaa-aaaaaaaaaaaa");
        when(repository.findSession(sessionId, STUDENT_ID)).thenReturn(Optional.of(new PracticeSessionRow(
                sessionId, STUDENT_ID, null, PracticeSessionStatus.IN_PROGRESS,
                20, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400)));
        when(repository.findQuestions(PAPER_ID, "LISTENING")).thenReturn(questions());
        when(repository.findAnswers(sessionId)).thenReturn(List.of());
        when(repository.markSubmitted(eq(sessionId), eq(STUDENT_ID), eq(0), anyInt(), any(Instant.class)))
                .thenReturn(0);

        assertThatThrownBy(() -> service.submitSession(sessionId.toString(), null))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.SESSION_ALREADY_SUBMITTED));
        verify(repository, never()).upsertAnswer(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("an unknown or empty paper is reported as 404 PRACTICE_PAPER_NOT_FOUND")
    void rejectsUnknownPaper() {
        UUID unknown = UUID.fromString("bbbbbbbb-bbbb-4bbb-8bbb-bbbbbbbbbbbb");
        when(repository.findPaper(unknown)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.startSession(
                unknown.toString(), new StartPaperSessionRequest("LISTENING")))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.PAPER_NOT_FOUND));

        when(repository.findPaper(PAPER_ID)).thenReturn(Optional.of(paper()));
        when(repository.findQuestions(PAPER_ID, "READING")).thenReturn(List.of());
        assertThatThrownBy(() -> service.startSession(
                PAPER_ID.toString(), new StartPaperSessionRequest("READING")))
                .isInstanceOf(PracticeException.class)
                .satisfies(ex -> assertThat(((PracticeException) ex).code())
                        .isEqualTo(PracticeErrorCodes.PAPER_NOT_FOUND));
    }

    @Test
    @DisplayName("an invalid questionNumber in the draft body fails with 400 VALIDATION_ERROR")
    void rejectsUnknownQuestionNumber() {
        UUID sessionId = UUID.fromString("cccccccc-cccc-4ccc-8ccc-cccccccccccc");
        when(repository.findSession(sessionId, STUDENT_ID)).thenReturn(Optional.of(new PracticeSessionRow(
                sessionId, STUDENT_ID, null, PracticeSessionStatus.IN_PROGRESS,
                20, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400)));
        when(repository.findQuestions(PAPER_ID, "LISTENING")).thenReturn(questions());

        assertThatThrownBy(() -> service.saveDraftAnswers(sessionId.toString(),
                new SavePaperAnswersRequest(List.of(new PaperAnswerInput(21, "A", null)))))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> assertThat(((AuthException) ex).details())
                        .extracting("field").contains("answers.questionNumber"));
        verify(repository, never()).upsertAnswer(any(), any(), any(), any(), any());
    }

    @Test
    @DisplayName("an ADMIN token cannot use the student paper API")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(service::listPapers).isInstanceOf(AccessDeniedException.class);
        verify(repository, never()).findPapersWithParts();
    }

    // --- fixtures ---

    private static ExamPaperRow paper() {
        return new ExamPaperRow(
                PAPER_ID, "Cambridge 18 Test 1", ExamModule.ACADEMIC, PaperLicenseStatus.UNRATED,
                "Practice paper", "自编模拟卷 1", Instant.parse("2026-12-24T08:00:00Z"));
    }

    private static List<PaperPartRow> parts() {
        return List.of(
                new PaperPartRow(PART_ONE_ID, PAPER_ID, PracticeSkill.LISTENING, 1, "Part 1",
                        "Library enquiry", "B1", "Questions 1-10", null, "/audio/part1.mp3", 1200),
                new PaperPartRow(PART_TWO_ID, PAPER_ID, PracticeSkill.LISTENING, 2, "Part 2",
                        "Campus tour", "B1", "Questions 11-20", null, "/audio/part2.mp3", 1200));
    }

    private static List<PaperQuestionRow> questions() {
        List<PaperQuestionRow> rows = new ArrayList<>(20);
        for (int number = 1; number <= 20; number++) {
            UUID partId = number <= 10 ? PART_ONE_ID : PART_TWO_ID;
            int seq = number <= 10 ? number : number - 10;
            String expected = number <= 10 ? "A" : "B";
            rows.add(new PaperQuestionRow(
                    questionId(number),
                    partId,
                    number,
                    seq,
                    QuestionType.SINGLE_CHOICE,
                    "{\"prompt\":\"Question " + number + "\",\"options\":[\"A\",\"B\"]}",
                    "{\"value\":\"" + expected + "\"}",
                    "{\"text\":\"Because.\"}"));
        }
        return rows;
    }

    private static List<PracticeAnswerRow> draftRows(UUID sessionId, List<PaperQuestionRow> questions) {
        List<PracticeAnswerRow> rows = new ArrayList<>(questions.size());
        for (PaperQuestionRow question : questions) {
            int number = question.number();
            String given = number <= 10 ? "A" : number <= 15 ? "B" : "A";
            rows.add(new PracticeAnswerRow(
                    UUID.randomUUID(), sessionId, question.id(),
                    "{\"value\":\"" + given + "\"}", null, Instant.parse("2026-12-24T08:02:00Z")));
        }
        return rows;
    }

    private static UUID questionId(int number) {
        return UUID.fromString(String.format("00000000-0000-4000-8000-%012d", number));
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
