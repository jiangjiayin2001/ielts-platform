package com.ielts.platform.business.practice.service;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeException;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.dto.PracticeAnswerSubmission;
import com.ielts.platform.business.practice.dto.PracticeHistoryDataDto;
import com.ielts.platform.business.practice.dto.PracticeResultDataDto;
import com.ielts.platform.business.practice.dto.PracticeResultItemDto;
import com.ielts.platform.business.practice.dto.QuestionSetListDataDto;
import com.ielts.platform.business.practice.dto.SubmitPracticeRequest;
import com.ielts.platform.business.practice.repository.PracticeRepository;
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
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

/**
 * Service-level rules of the practice slice: ownership scoping, whole-set validation, deterministic
 * grading and the ADR 0004 conditional-submit branches. Persistence is mocked so the assertions
 * describe the service contract rather than SQL behaviour (that lives in the mapper binding test).
 */
class PracticeServiceTest {

    private static final UUID STUDENT_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID SESSION_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID QUESTION_SET_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID QUESTION_ONE_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID QUESTION_TWO_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final UUID QUESTION_THREE_ID = UUID.fromString("66666666-6666-4666-8666-666666666666");

    private PracticeRepository repository;
    private QuestionSetCache questionSetCache;
    private PracticeService service;

    @BeforeEach
    void setUp() {
        repository = mock(PracticeRepository.class);
        questionSetCache = mock(QuestionSetCache.class);
        service = new PracticeService(repository, new ObjectMapper(), questionSetCache);
        authenticate(UserRole.STUDENT);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("submit grades every answer and returns the score summary")
    void submitGradesAnswers() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                question(QUESTION_ONE_ID, 1, "{\"value\":\"B\"}"),
                question(QUESTION_TWO_ID, 2, "{\"value\":\"NOT GIVEN\"}")));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any())).thenReturn(1);

        PracticeResultDataDto result = service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "b"),
                        new PracticeAnswerSubmission(QUESTION_TWO_ID.toString(), "True")),
                42));

        assertThat(result.result().correctCount()).isEqualTo(1);
        assertThat(result.result().totalQuestions()).isEqualTo(2);
        assertThat(result.result().scorePercent()).isEqualTo(50);
        assertThat(result.result().status()).isEqualTo(PracticeSessionStatus.SUBMITTED.toDatabase());
        assertThat(result.items()).hasSize(2);
        assertThat(result.items())
                .extracting(PracticeResultItemDto::givenAnswer)
                .containsExactly("B", "TRUE");
        assertThat(result.items())
                .extracting(PracticeResultItemDto::correct)
                .containsExactly(true, false);
        verify(repository, never()).findAnswers(SESSION_ID);

        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<PracticeAnswerRow>> answersCaptor = ArgumentCaptor.forClass(List.class);
        verify(repository).createAnswers(answersCaptor.capture());
        assertThat(answersCaptor.getValue()).hasSize(2);
        assertThat(answersCaptor.getValue().get(0).correct()).isTrue();
        assertThat(answersCaptor.getValue().get(1).correct()).isFalse();
    }

    @Test
    @DisplayName("getResult re-reads persisted answers from the repository")
    void getResultReadsAnswersFromRepository() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(submittedSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                question(QUESTION_ONE_ID, 1, "{\"value\":\"B\"}")));
        when(repository.findAnswers(SESSION_ID)).thenReturn(List.of(new PracticeAnswerRow(
                UUID.randomUUID(), SESSION_ID, QUESTION_ONE_ID, "{\"value\":\"B\"}", true,
                Instant.parse("2026-12-24T08:05:00Z"))));

        PracticeResultDataDto result = service.getResult(SESSION_ID.toString());

        assertThat(result.result().submittedAt()).isEqualTo("2026-12-24T08:05:00Z");
        assertThat(result.result().scorePercent()).isEqualTo(100);
        assertThat(result.items()).singleElement().satisfies(item -> {
            assertThat(item.givenAnswer()).isEqualTo("B");
            assertThat(item.correct()).isTrue();
        });
        verify(repository).findAnswers(SESSION_ID);
    }

    @Test
    @DisplayName("listQuestionSets serves cached rows without querying the repository")
    void listQuestionSetsUsesCacheOnHit() {
        when(questionSetCache.get()).thenReturn(Optional.of(List.of(
                new QuestionSetRow(QUESTION_SET_ID, "Reading set 1", PracticeSkill.READING, "B1", null, 3))));

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).hasSize(1);
        assertThat(data.items().get(0).id()).isEqualTo(QUESTION_SET_ID.toString());
        assertThat(data.items().get(0).skill()).isEqualTo("READING");
        assertThat(data.items().get(0).questionCount()).isEqualTo(3);
        verify(repository, never()).findQuestionSets();
        verify(questionSetCache, never()).put(any());
    }

    @Test
    @DisplayName("listQuestionSets queries once and caches the result after a cache miss")
    void listQuestionSetsCachesDatabaseResultOnMiss() {
        List<QuestionSetRow> rows = List.of(
                new QuestionSetRow(QUESTION_SET_ID, "Reading set 1", PracticeSkill.READING, "B1", null, 3));
        when(questionSetCache.get()).thenReturn(Optional.empty());
        when(repository.findQuestionSets()).thenReturn(rows);

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).hasSize(1);
        verify(repository).findQuestionSets();
        verify(questionSetCache).put(rows);
    }

    @Test
    @DisplayName("an empty question-set list is cached too, avoiding repeated cache-penetration reads")
    void listQuestionSetsCachesEmptyListOnMiss() {
        when(questionSetCache.get()).thenReturn(Optional.empty());
        when(repository.findQuestionSets()).thenReturn(List.of());

        QuestionSetListDataDto data = service.listQuestionSets();

        assertThat(data.items()).isEmpty();
        verify(repository).findQuestionSets();
        verify(questionSetCache).put(List.of());
    }

    @Test
    @DisplayName("a partial submission is rejected instead of scoring missing questions as wrong")
    void rejectsPartialSubmission() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(question(QUESTION_ONE_ID, 1, "{\"value\":\"B\"}")));

        assertThatThrownBy(() -> service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "")), 5)))
                .isInstanceOf(AuthException.class);

        verify(repository, never()).submitSession(any(), any(), anyInt(), anyInt(), any());
    }

    @Test
    @DisplayName("a duplicate answer for the same question is rejected")
    void rejectsDuplicateAnswer() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                question(QUESTION_ONE_ID, 1, "{\"value\":\"A\"}")))
        ;

        assertThatThrownBy(() -> service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "A"),
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "B")), 5)))
                .isInstanceOf(AuthException.class);
    }

    @Test
    @DisplayName("a session that lost the conditional UPDATE reports a conflict and writes no answer row")
    void reportsConflictWhenConditionalUpdateLoses() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(question(QUESTION_ONE_ID, 1, "{\"value\":\"A\"}")));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any())).thenReturn(0);

        assertThatThrownBy(() -> service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "A")), 9)))
                .isInstanceOf(PracticeException.class)
                .hasMessageContaining("already been submitted");

        verify(repository, never()).createAnswers(any());
    }

    @Test
    @DisplayName("an attempt owned by another learner is reported as not found, not forbidden")
    void hidesForeignSession() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.getSession(SESSION_ID.toString()))
                .isInstanceOf(PracticeException.class)
                .hasMessageContaining("does not exist");
    }

    @Test
    @DisplayName("an ADMIN token cannot use the learner practice API")
    void rejectsAdminCaller() {
        authenticate(UserRole.ADMIN);

        assertThatThrownBy(service::listQuestionSets).isInstanceOf(AccessDeniedException.class);
    }

    @Test
    @DisplayName("startSession stores an IN_PROGRESS attempt with the authenticated learner")
    void startSessionUsesAuthenticatedLearner() {
        when(repository.findQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(
                new com.ielts.platform.business.practice.domain.QuestionSetRow(
                        QUESTION_SET_ID, "Reading set 1", com.ielts.platform.business.practice.domain.PracticeSkill.READING, "B1", null, 1)));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(question(QUESTION_ONE_ID, 1, "{\"value\":\"B\"}")));

        service.startSession(new com.ielts.platform.business.practice.dto.StartPracticeRequest(QUESTION_SET_ID.toString()));

        ArgumentCaptor<PracticeSessionRow> captor = ArgumentCaptor.forClass(PracticeSessionRow.class);
        verify(repository).createSession(captor.capture());
        assertThat(captor.getValue().userId()).isEqualTo(STUDENT_ID);
        assertThat(captor.getValue().status()).isEqualTo(PracticeSessionStatus.IN_PROGRESS);
        assertThat(captor.getValue().totalQuestions()).isEqualTo(1);
    }

    @Test
    @DisplayName("a judgement answer stored as TRUE/FALSE/NOT GIVEN also grades the learner's option label")
    void gradesJudgementQuestionByOptionLabel() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                judgementQuestion(QUESTION_ONE_ID, 1, "{\"value\":\"NOT GIVEN\"}"),
                judgementQuestion(QUESTION_TWO_ID, 2, "{\"value\":\"TRUE\"}")));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any())).thenReturn(1);

        PracticeResultDataDto result = service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(
                        // 学员端按选项位置回传 C：NOT GIVEN 是第三个选项。
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "C"),
                        new PracticeAnswerSubmission(QUESTION_TWO_ID.toString(), "B")),
                30));

        assertThat(result.result().correctCount()).isEqualTo(1);
        assertThat(gradedAnswers()).containsExactly(true, false);
    }

    @Test
    @DisplayName("a single-choice answer stored as a label also grades the option text the learner sent")
    void gradesSingleChoiceStoredAsLabel() {
        when(repository.findSession(SESSION_ID, STUDENT_ID)).thenReturn(Optional.of(inProgressSession()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                new QuestionRow(QUESTION_ONE_ID, 1, QuestionType.SINGLE_CHOICE,
                        "{\"prompt\":\"Main purpose?\",\"options\":[\"reduce traffic\",\"raise taxes\"]}",
                        "{\"value\":\"A\"}", "{\"text\":\"Because.\"}"),
                question(QUESTION_TWO_ID, 2, "{\"value\":\"A\"}")));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any())).thenReturn(1);

        PracticeResultDataDto result = service.submitSession(SESSION_ID.toString(), new SubmitPracticeRequest(
                List.of(
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "reduce traffic"),
                        new PracticeAnswerSubmission(QUESTION_TWO_ID.toString(), "B")),
                30));

        assertThat(result.result().correctCount()).isEqualTo(1);
        assertThat(gradedAnswers()).containsExactly(true, false);
    }

    @Test
    @DisplayName("essay answers are not graded, keep their text and only gradable questions count")
    void submitWithEssayUsesGradableDenominator() {
        when(repository.findSession(SESSION_ID, STUDENT_ID))
                .thenReturn(Optional.of(inProgressSession(3)));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                question(QUESTION_ONE_ID, 1, "{\"value\":\"B\"}"),
                question(QUESTION_TWO_ID, 2, "{\"value\":\"A\"}"),
                essayQuestion(QUESTION_THREE_ID, 3)));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any()))
                .thenReturn(1);

        PracticeResultDataDto result = service.submitSession(SESSION_ID.toString(),
                new SubmitPracticeRequest(List.of(
                        new PracticeAnswerSubmission(QUESTION_ONE_ID.toString(), "B"),
                        new PracticeAnswerSubmission(QUESTION_TWO_ID.toString(), "B"),
                        new PracticeAnswerSubmission(QUESTION_THREE_ID.toString(),
                                "  Libraries still matter.  ")),
                        600));

        assertThat(result.result().totalQuestions()).isEqualTo(3);
        assertThat(result.result().correctCount()).isEqualTo(1);
        // 分母是可判分题数 2，不是总题数 3。
        assertThat(result.result().scorePercent()).isEqualTo(50);
        assertThat(result.items())
                .extracting(PracticeResultItemDto::gradable)
                .containsExactly(true, true, false);
        PracticeResultItemDto essayItem = result.items().get(2);
        assertThat(essayItem.correct()).isNull();
        assertThat(essayItem.correctAnswer()).isNull();
        assertThat(essayItem.givenAnswer()).isEqualTo("Libraries still matter.");
        assertThat(gradedAnswers()).containsExactly(Boolean.TRUE, Boolean.FALSE, null);
    }

    @Test
    @DisplayName("an essay-only attempt returns null scorePercent instead of dividing by zero")
    void essayOnlyAttemptHasNullScorePercent() {
        when(repository.findSession(SESSION_ID, STUDENT_ID))
                .thenReturn(Optional.of(inProgressSession(1)));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(List.of(
                essayQuestion(QUESTION_THREE_ID, 1)));
        when(repository.submitSession(eq(SESSION_ID), eq(STUDENT_ID), anyInt(), anyInt(), any()))
                .thenReturn(1);

        PracticeResultDataDto result = service.submitSession(SESSION_ID.toString(),
                new SubmitPracticeRequest(List.of(
                        new PracticeAnswerSubmission(QUESTION_THREE_ID.toString(), "My essay.")), 60));

        assertThat(result.result().correctCount()).isZero();
        assertThat(result.result().scorePercent()).isNull();
        assertThat(result.result().totalQuestions()).isEqualTo(1);
        assertThat(result.items()).singleElement().satisfies(item -> {
            assertThat(item.gradable()).isFalse();
            assertThat(item.correct()).isNull();
        });
        assertThat(gradedAnswers()).containsExactly((Boolean) null);
    }

    @Test
    @DisplayName("history delegates the submitted-only filter to the repository and never queries IN_PROGRESS")
    void historyExcludesInProgressSessionsViaSubmittedFilter() {
        when(repository.findSubmittedHistory(
                eq(STUDENT_ID), eq(PracticeSessionStatus.SUBMITTED.toDatabase()), eq(20)))
                .thenReturn(List.of(new PracticeHistoryRow(
                        SESSION_ID, "Reading set 1", "READING",
                        Instant.parse("2026-12-24T08:05:00Z"), 2, 2, 1, 60)));

        PracticeHistoryDataDto history = service.getHistory(null);

        assertThat(history.items()).hasSize(1);
        assertThat(history.items().get(0).sessionId()).isEqualTo(SESSION_ID.toString());
        verify(repository).findSubmittedHistory(STUDENT_ID, PracticeSessionStatus.SUBMITTED.toDatabase(), 20);
        verify(repository, never()).findSubmittedHistory(
                eq(STUDENT_ID), eq(PracticeSessionStatus.IN_PROGRESS.toDatabase()), anyInt());
    }

    /** 取写入库的每行判分结果；result.items 的 correct 来自持久层，单测里仓储是 mock 所以看这个。 */
    private List<Boolean> gradedAnswers() {
        @SuppressWarnings("unchecked")
        ArgumentCaptor<List<com.ielts.platform.business.practice.domain.PracticeAnswerRow>> captor =
                ArgumentCaptor.forClass(List.class);
        verify(repository).createAnswers(captor.capture());
        return captor.getValue().stream()
                .map(com.ielts.platform.business.practice.domain.PracticeAnswerRow::correct)
                .toList();
    }

    private static PracticeSessionRow inProgressSession() {
        return inProgressSession(2);
    }

    private static PracticeSessionRow inProgressSession(int totalQuestions) {
        return new PracticeSessionRow(
                SESSION_ID, STUDENT_ID, QUESTION_SET_ID, PracticeSessionStatus.IN_PROGRESS,
                totalQuestions, null, null, Instant.parse("2026-12-24T08:00:00Z"), null);
    }

    private static QuestionRow essayQuestion(UUID id, int seq) {
        return new QuestionRow(
                id, seq, QuestionType.ESSAY,
                "{\"prompt\":\"Write about libraries.\",\"minWords\":250}",
                "{}",
                "{\"text\":\"This essay is not graded automatically.\"}");
    }

    private static PracticeSessionRow submittedSession() {
        return new PracticeSessionRow(
                SESSION_ID, STUDENT_ID, QUESTION_SET_ID, PracticeSessionStatus.SUBMITTED,
                1, 1, 30, Instant.parse("2026-12-24T08:00:00Z"), Instant.parse("2026-12-24T08:05:00Z"));
    }

    private static QuestionRow question(UUID id, int seq, String answerJson) {
        return new QuestionRow(
                id, seq, QuestionType.SINGLE_CHOICE,
                "{\"prompt\":\"Question " + seq + "\",\"options\":[\"A\",\"B\"]}",
                answerJson,
                "{\"text\":\"Because.\"}");
    }

    private static QuestionRow judgementQuestion(UUID id, int seq, String answerJson) {
        return new QuestionRow(
                id, seq, QuestionType.TRUE_FALSE_NOT_GIVEN,
                "{\"prompt\":\"Statement " + seq + "\",\"options\":[\"TRUE\",\"FALSE\",\"NOT GIVEN\"]}",
                answerJson,
                "{\"text\":\"Because.\"}");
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
