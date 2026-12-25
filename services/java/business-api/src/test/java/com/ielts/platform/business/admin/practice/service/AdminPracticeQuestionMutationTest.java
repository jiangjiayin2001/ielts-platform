package com.ielts.platform.business.admin.practice.service;

import com.ielts.platform.business.admin.domain.AdminException;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeErrorCodes;
import com.ielts.platform.business.admin.practice.domain.AdminPracticeLicenseStatus;
import com.ielts.platform.business.admin.practice.domain.AdminQuestionSetRow;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDeletedDto;
import com.ielts.platform.business.admin.practice.dto.AdminQuestionDto;
import com.ielts.platform.business.admin.practice.dto.PatchQuestionRequest;
import com.ielts.platform.business.admin.practice.repository.AdminPracticeRepository;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.identity.repository.AuditLogRepository;
import com.ielts.platform.business.identity.security.RoleAuthority;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.practice.cache.QuestionSetCache;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionRow;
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
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

/**
 * Service rules of the T48 single-question mutation endpoints: PATCH preserves seq and validates
 * against the merged type, DELETE compacts the remaining seq values and refuses to delete the last
 * question, and both endpoints keep the ADMIN double gate with audit + cache eviction.
 */
class AdminPracticeQuestionMutationTest {

    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID QUESTION_SET_ID = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID QUESTION_ONE_ID = UUID.fromString("33333333-3333-4333-8333-333333333331");
    private static final UUID QUESTION_TWO_ID = UUID.fromString("33333333-3333-4333-8333-333333333332");
    private static final UUID QUESTION_THREE_ID = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final String CLIENT_IP = "203.0.113.88";
    private static final String OLD_CONTENT = "{\"prompt\":\"Question 1\",\"options\":[\"A\",\"B\"]}";
    private static final String OLD_ANSWER = "{\"value\":\"A\"}";
    private static final String NEW_CONTENT = "{\"prompt\":\"Updated stem\",\"options\":[\"A\",\"B\"]}";
    private static final String NEW_ANSWER = "{\"value\":\"B\"}";
    private static final String EXPLANATION_JSON = "{\"text\":\"Because.\"}";

    private AdminPracticeRepository repository;
    private AuditLogRepository auditLogRepository;
    private QuestionSetCache questionSetCache;
    private AdminPracticeService service;

    @BeforeEach
    void setUp() {
        repository = mock(AdminPracticeRepository.class);
        auditLogRepository = mock(AuditLogRepository.class);
        questionSetCache = mock(QuestionSetCache.class);
        service = new AdminPracticeService(
                repository, auditLogRepository, new ObjectMapper(), questionSetCache);
        authenticate(UserRole.ADMIN);
    }

    @AfterEach
    void tearDown() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("PATCH returns the new content while keeping seq unchanged, audits and evicts cache")
    void updatesQuestionContentAndKeepsSeq() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestion(QUESTION_SET_ID, QUESTION_TWO_ID))
                .thenReturn(Optional.of(questionRow(QUESTION_TWO_ID, 2, QuestionType.SINGLE_CHOICE)));

        AdminQuestionDto updated = service.updateQuestion(
                QUESTION_SET_ID.toString(),
                QUESTION_TWO_ID.toString(),
                new PatchQuestionRequest(null, NEW_CONTENT, NEW_ANSWER, EXPLANATION_JSON),
                CLIENT_IP);

        assertThat(updated.id()).isEqualTo(QUESTION_TWO_ID.toString());
        assertThat(updated.seq()).isEqualTo(2);
        assertThat(updated.type()).isEqualTo("SINGLE_CHOICE");
        assertThat(updated.content()).isEqualTo(NEW_CONTENT);
        assertThat(updated.answer()).isEqualTo(NEW_ANSWER);
        assertThat(updated.explanation()).isEqualTo(EXPLANATION_JSON);
        verify(repository).updateQuestion(
                eq(QUESTION_SET_ID),
                eq(QUESTION_TWO_ID),
                eq(QuestionType.SINGLE_CHOICE),
                eq(NEW_CONTENT),
                eq(NEW_ANSWER),
                eq(EXPLANATION_JSON));
        verify(questionSetCache).evict();

        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo(AdminPracticeService.ACTION_QUESTION_UPDATE);
        assertThat(captor.getValue().note()).contains(QUESTION_SET_ID.toString());
    }

    @Test
    @DisplayName("PATCH validates the payload against the merged type when type is omitted")
    void validatesAgainstMergedTypeWhenTypeOmitted() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestion(QUESTION_SET_ID, QUESTION_TWO_ID))
                .thenReturn(Optional.of(questionRow(QUESTION_TWO_ID, 2, QuestionType.TRUE_FALSE_NOT_GIVEN)));

        assertThatThrownBy(() -> service.updateQuestion(
                QUESTION_SET_ID.toString(),
                QUESTION_TWO_ID.toString(),
                new PatchQuestionRequest(null, "{\"prompt\":\"Statement\"}", "{\"value\":\"YES\"}", null),
                CLIENT_IP))
                .isInstanceOf(AuthException.class)
                .satisfies(ex -> {
                    AuthException authEx = (AuthException) ex;
                    assertThat(authEx.status()).isEqualTo(HttpStatus.BAD_REQUEST);
                    assertThat(authEx.code()).isEqualTo(AuthErrorCodes.VALIDATION_ERROR);
                    assertThat(authEx.details()).extracting("field").contains("answer.value");
                });

        verify(repository, never()).updateQuestion(any(), any(), any(), any(), any(), any());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("PATCH rejects a question id that does not belong to the path's question set with 404")
    void updateRejectsQuestionFromAnotherSet() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestion(QUESTION_SET_ID, QUESTION_TWO_ID)).thenReturn(Optional.empty());

        assertThatThrownBy(() -> service.updateQuestion(
                QUESTION_SET_ID.toString(),
                QUESTION_TWO_ID.toString(),
                new PatchQuestionRequest(null, NEW_CONTENT, NEW_ANSWER, null),
                CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_NOT_FOUND);
                });

        verify(repository, never()).updateQuestion(any(), any(), any(), any(), any(), any());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("DELETE of a middle question removes it and compacts the remaining seq into 1..N")
    void deleteMiddleQuestionCompactsRemainingSeq() {
        List<QuestionRow> questions = List.of(
                questionRow(QUESTION_ONE_ID, 1, QuestionType.SINGLE_CHOICE),
                questionRow(QUESTION_TWO_ID, 2, QuestionType.SINGLE_CHOICE),
                questionRow(QUESTION_THREE_ID, 3, QuestionType.SINGLE_CHOICE));
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestions(QUESTION_SET_ID)).thenReturn(questions);

        AdminQuestionDeletedDto deleted = service.deleteQuestion(
                QUESTION_SET_ID.toString(), QUESTION_TWO_ID.toString(), CLIENT_IP);

        assertThat(deleted.deleted()).isTrue();
        verify(repository).deleteQuestion(QUESTION_SET_ID, QUESTION_TWO_ID);
        // maxSeq = 3, so offset = 4: the remaining row with seq 3 moves 3 -> 7 -> 2, leaving 1, 2.
        verify(repository).compactSeqsAfterDelete(QUESTION_SET_ID, 2, 4);
        List<Integer> remainingSeqs = questions.stream()
                .filter(question -> !question.id().equals(QUESTION_TWO_ID))
                .map(question -> question.seq() > 2 ? question.seq() - 1 : question.seq())
                .sorted()
                .toList();
        assertThat(remainingSeqs).containsExactly(1, 2);
        verify(questionSetCache).evict();

        ArgumentCaptor<AuditEntry> captor = ArgumentCaptor.forClass(AuditEntry.class);
        verify(auditLogRepository).record(captor.capture());
        assertThat(captor.getValue().action()).isEqualTo(AdminPracticeService.ACTION_QUESTION_DELETE);
        assertThat(captor.getValue().note()).contains(QUESTION_SET_ID.toString());
    }

    @Test
    @DisplayName("DELETE of the last remaining question returns 409 ADMIN_PRACTICE_QUESTION_LAST_ONE")
    void deleteLastQuestionReturns409() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestions(QUESTION_SET_ID))
                .thenReturn(List.of(questionRow(QUESTION_ONE_ID, 1, QuestionType.SINGLE_CHOICE)));

        assertThatThrownBy(() -> service.deleteQuestion(
                QUESTION_SET_ID.toString(), QUESTION_ONE_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_LAST_ONE);
                    assertThat(adminEx.getMessage()).contains("题组至少要保留一道题");
                });

        verify(repository, never()).deleteQuestion(any(), any());
        verify(repository, never()).compactSeqsAfterDelete(any(), anyInt(), anyInt());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("DELETE of a question with learner answers returns 409 ADMIN_PRACTICE_QUESTION_IN_USE")
    void deleteQuestionWithAnswersReturns409() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestions(QUESTION_SET_ID))
                .thenReturn(List.of(
                        questionRow(QUESTION_ONE_ID, 1, QuestionType.SINGLE_CHOICE),
                        questionRow(QUESTION_TWO_ID, 2, QuestionType.SINGLE_CHOICE)));
        when(repository.questionHasAnswers(QUESTION_TWO_ID)).thenReturn(true);

        assertThatThrownBy(() -> service.deleteQuestion(
                QUESTION_SET_ID.toString(), QUESTION_TWO_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.CONFLICT);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_IN_USE);
                    assertThat(adminEx.getMessage()).contains("已经有学员作答记录");
                });

        verify(repository, never()).deleteQuestion(any(), any());
        verify(repository, never()).compactSeqsAfterDelete(any(), anyInt(), anyInt());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("DELETE of an unknown question returns 404 ADMIN_PRACTICE_QUESTION_NOT_FOUND")
    void deleteUnknownQuestionReturns404() {
        when(repository.lockQuestionSet(QUESTION_SET_ID)).thenReturn(Optional.of(questionSetRow()));
        when(repository.findQuestions(QUESTION_SET_ID))
                .thenReturn(List.of(questionRow(QUESTION_ONE_ID, 1, QuestionType.SINGLE_CHOICE)));

        assertThatThrownBy(() -> service.deleteQuestion(
                QUESTION_SET_ID.toString(), QUESTION_TWO_ID.toString(), CLIENT_IP))
                .isInstanceOf(AdminException.class)
                .satisfies(ex -> {
                    AdminException adminEx = (AdminException) ex;
                    assertThat(adminEx.status()).isEqualTo(HttpStatus.NOT_FOUND);
                    assertThat(adminEx.code()).isEqualTo(AdminPracticeErrorCodes.QUESTION_NOT_FOUND);
                });

        verify(repository, never()).deleteQuestion(any(), any());
        verifyNoInteractions(auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    @Test
    @DisplayName("a STUDENT token cannot update or delete questions")
    void rejectsStudentCaller() {
        authenticate(UserRole.STUDENT);
        PatchQuestionRequest request = new PatchQuestionRequest(null, NEW_CONTENT, NEW_ANSWER, null);

        assertThatThrownBy(() -> service.updateQuestion(
                QUESTION_SET_ID.toString(), QUESTION_TWO_ID.toString(), request, CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);
        assertThatThrownBy(() -> service.deleteQuestion(
                QUESTION_SET_ID.toString(), QUESTION_TWO_ID.toString(), CLIENT_IP))
                .isInstanceOf(AccessDeniedException.class);

        verifyNoInteractions(repository, auditLogRepository);
        verify(questionSetCache, never()).evict();
    }

    private static QuestionRow questionRow(UUID id, int seq, QuestionType type) {
        return new QuestionRow(id, seq, type, OLD_CONTENT, OLD_ANSWER, null);
    }

    private static AdminQuestionSetRow questionSetRow() {
        return new AdminQuestionSetRow(
                QUESTION_SET_ID,
                "Reading set 1",
                PracticeSkill.READING,
                "B1",
                null,
                AdminPracticeLicenseStatus.INTERNAL,
                3,
                Instant.parse("2026-12-24T08:00:00Z"));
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
