package com.ielts.platform.business.practice.api;

import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.identity.api.InMemoryIdentityRepositories;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AccessTokenService;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeErrorCodes;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.repository.PracticeRepository;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.context.annotation.Primary;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.time.Instant;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * HTTP-level authorization and state-machine tests of the practice slice: real security filter
 * chain, method security, MockMvc and in-memory repositories (no database or Redis connection).
 */
@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(PracticeAuthorizationTest.FakePracticeConfiguration.class)
class PracticeAuthorizationTest {

    private static final String CLIENT_IP = "203.0.113.88";
    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_A = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID STUDENT_B = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID QUESTION_SET_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID QUESTION_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final UUID SESSION_A_ID = UUID.fromString("66666666-6666-4666-8666-666666666666");
    private static final UUID SESSION_B_ID = UUID.fromString("77777777-7777-4777-8777-777777777777");
    private static final UUID UNKNOWN_SESSION_ID = UUID.fromString("99999999-9999-4999-8999-999999999999");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private InMemoryPracticeRepository fakePractice;

    @BeforeEach
    void resetState() {
        fakePractice.clear();
    }

    @Test
    void anonymousListQuestionSetsReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/practice/question-sets")
                        .header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, AuthErrorCodes.UNAUTHORIZED, 401);
        assertNoStore(result);
    }

    @Test
    void adminTokenListQuestionSetsReturns403Forbidden() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedGet("/api/v1/practice/question-sets", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelope(result, AdminErrorCodes.FORBIDDEN, 403);
        assertNoStore(result);
    }

    @Test
    void studentReadingAnotherStudentsSessionReturns404WithoutExistenceLeak() throws Exception {
        fakePractice.seedSession(session(SESSION_B_ID, STUDENT_B, PracticeSessionStatus.IN_PROGRESS));

        MvcResult foreign = mockMvc.perform(authenticatedGet("/api/v1/practice/sessions/" + SESSION_B_ID, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        DocumentContext foreignJson = assertErrorEnvelope(foreign, PracticeErrorCodes.SESSION_NOT_FOUND, 404);
        assertNoStore(foreign);

        MvcResult unknown = mockMvc.perform(authenticatedGet("/api/v1/practice/sessions/" + UNKNOWN_SESSION_ID, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        DocumentContext unknownJson = assertErrorEnvelope(unknown, PracticeErrorCodes.SESSION_NOT_FOUND, 404);

        assertThat((String) foreignJson.read("$.error.message"))
                .isEqualTo(PracticeErrorCodes.MESSAGE_SESSION_NOT_FOUND)
                .isEqualTo(unknownJson.read("$.error.message"));
    }

    @Test
    void submittingAlreadySubmittedSessionReturns409AlreadySubmitted() throws Exception {
        seedStudentAAttempt();
        String body = submitBody();

        mockMvc.perform(authenticatedPost("/api/v1/practice/sessions/" + SESSION_A_ID + "/submit", STUDENT_A, UserRole.STUDENT, body))
                .andExpect(status().isOk());

        MvcResult conflict = mockMvc.perform(authenticatedPost("/api/v1/practice/sessions/" + SESSION_A_ID + "/submit", STUDENT_A, UserRole.STUDENT, body))
                .andExpect(status().isConflict())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(conflict, PracticeErrorCodes.SESSION_ALREADY_SUBMITTED, 409);
        assertThat((String) json.read("$.error.message"))
                .isEqualTo(PracticeErrorCodes.MESSAGE_SESSION_ALREADY_SUBMITTED);
        assertNoStore(conflict);
        assertThat(fakePractice.answersOf(SESSION_A_ID)).hasSize(1);
    }

    @Test
    void readingResultOfInProgressSessionReturns409SessionNotSubmitted() throws Exception {
        fakePractice.seedSession(session(SESSION_A_ID, STUDENT_A, PracticeSessionStatus.IN_PROGRESS));

        MvcResult conflict = mockMvc.perform(authenticatedGet("/api/v1/practice/sessions/" + SESSION_A_ID + "/result", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isConflict())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(conflict, PracticeErrorCodes.SESSION_NOT_SUBMITTED, 409);
        assertThat((String) json.read("$.error.message"))
                .isEqualTo(PracticeErrorCodes.MESSAGE_SESSION_NOT_SUBMITTED);
        assertNoStore(conflict);
    }

    // --- helpers ---

    private void seedStudentAAttempt() {
        fakePractice.seedQuestions(QUESTION_SET_ID, List.of(new QuestionRow(
                QUESTION_ID,
                1,
                QuestionType.SINGLE_CHOICE,
                "{\"prompt\":\"Question 1\",\"options\":[\"A\",\"B\"]}",
                "{\"value\":\"A\"}",
                "{\"text\":\"Because.\"}")));
        fakePractice.seedSession(new PracticeSessionRow(
                SESSION_A_ID,
                STUDENT_A,
                QUESTION_SET_ID,
                PracticeSessionStatus.IN_PROGRESS,
                1,
                null,
                null,
                Instant.parse("2026-12-24T08:00:00Z"),
                null));
    }

    private static PracticeSessionRow session(UUID id, UUID userId, PracticeSessionStatus status) {
        return new PracticeSessionRow(
                id, userId, QUESTION_SET_ID, status, 1,
                status == PracticeSessionStatus.SUBMITTED ? 1 : null,
                status == PracticeSessionStatus.SUBMITTED ? 12 : null,
                Instant.parse("2026-12-24T08:00:00Z"),
                status == PracticeSessionStatus.SUBMITTED ? Instant.parse("2026-12-24T08:02:00Z") : null);
    }

    private static String submitBody() {
        return "{\"answers\":[{\"questionId\":\"" + QUESTION_ID + "\",\"answer\":\"A\"}],\"elapsedSeconds\":12}";
    }

    private MockHttpServletRequestBuilder authenticatedGet(String path, UUID userId, UserRole role) {
        return get(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP);
    }

    private MockHttpServletRequestBuilder authenticatedPost(String path, UUID userId, UserRole role, String body) {
        return post(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String bearer(UUID userId, UserRole role) {
        return "Bearer " + accessTokenService.issue(userId, role, Instant.now());
    }

    private static DocumentContext assertErrorEnvelope(MvcResult result, String expectedCode, int expectedStatus)
            throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        assertThat((String) json.read("$.error.code")).isEqualTo(expectedCode);
        assertThat((String) json.read("$.error.message")).isNotBlank();
        assertThat((String) json.read("$.error.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        return json;
    }

    private static void assertNoStore(MvcResult result) {
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    }

    /** In-memory practice double emulating user_id-scoped reads and conditional submit updates. */
    static final class InMemoryPracticeRepository implements PracticeRepository {

        private final ConcurrentHashMap<UUID, PracticeSessionRow> sessions = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, List<QuestionRow>> questionsBySet = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<UUID, List<PracticeAnswerRow>> answersBySession = new ConcurrentHashMap<>();

        void clear() {
            sessions.clear();
            questionsBySet.clear();
            answersBySession.clear();
        }

        void seedSession(PracticeSessionRow session) {
            sessions.put(session.id(), session);
        }

        void seedQuestions(UUID questionSetId, List<QuestionRow> questions) {
            questionsBySet.put(questionSetId, List.copyOf(questions));
        }

        List<PracticeAnswerRow> answersOf(UUID sessionId) {
            return List.copyOf(answersBySession.getOrDefault(sessionId, List.of()));
        }

        @Override
        public List<QuestionSetProgressRow> findQuestionSetProgress(UUID userId) {
            return List.of();
        }

        @Override
        public List<QuestionSetRow> findQuestionSets() {
            return List.of();
        }

        @Override
        public Optional<QuestionSetRow> findQuestionSet(UUID questionSetId) {
            return Optional.empty();
        }

        @Override
        public List<QuestionRow> findQuestions(UUID questionSetId) {
            return questionsBySet.getOrDefault(questionSetId, List.of());
        }

        @Override
        public Optional<QuestionRow> findQuestion(UUID questionId) {
            return Optional.empty();
        }

        @Override
        public Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId) {
            PracticeSessionRow session = sessions.get(sessionId);
            if (session == null || !session.userId().equals(userId)) {
                return Optional.empty();
            }
            return Optional.of(session);
        }

        @Override
        public List<PracticeAnswerRow> findAnswers(UUID sessionId) {
            return answersOf(sessionId);
        }

        @Override
        public List<PracticeHistoryRow> findSubmittedHistory(UUID userId, String status, int limit) {
            return sessions.values().stream()
                    .filter(s -> s.userId().equals(userId) && status.equals(s.status().toDatabase()))
                    .sorted(Comparator
                            .comparing((PracticeSessionRow s) -> s.submittedAt() == null)
                            .thenComparing(PracticeSessionRow::submittedAt,
                                    Comparator.nullsLast(Comparator.reverseOrder()))
                            .thenComparing(PracticeSessionRow::startedAt, Comparator.reverseOrder())
                            .thenComparing(s -> s.id().toString()))
                    .limit(limit)
                    .map(s -> new PracticeHistoryRow(
                            s.id(), "已下架题集", "READING", s.submittedAt(), s.totalQuestions(),
                            s.totalQuestions(), s.correctCount(), s.elapsedSeconds()))
                    .toList();
        }

        @Override
        public void createSession(PracticeSessionRow session) {
            sessions.put(session.id(), session);
        }

        @Override
        public int submitSession(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt) {
            PracticeSessionRow current = findSession(sessionId, userId).orElse(null);
            if (current == null || current.status() != PracticeSessionStatus.IN_PROGRESS) {
                return 0;
            }
            sessions.put(sessionId, new PracticeSessionRow(
                    current.id(), current.userId(), current.questionSetId(), PracticeSessionStatus.SUBMITTED,
                    current.totalQuestions(), correctCount, elapsedSeconds, current.startedAt(), submittedAt));
            return 1;
        }

        @Override
        public void createAnswers(List<PracticeAnswerRow> answers) {
            for (PracticeAnswerRow answer : answers) {
                answersBySession.computeIfAbsent(answer.sessionId(), ignored -> new ArrayList<>()).add(answer);
            }
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakePracticeConfiguration {

        @Bean
        @Primary
        InMemoryPracticeRepository inMemoryPracticeRepository() {
            return new InMemoryPracticeRepository();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeIdentityUserRepository fakeIdentityUserRepository() {
            return new InMemoryIdentityRepositories.FakeIdentityUserRepository();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeRefreshTokenRepository fakeRefreshTokenRepository() {
            return new InMemoryIdentityRepositories.FakeRefreshTokenRepository();
        }

        @Bean
        @Primary
        InMemoryIdentityRepositories.FakeAuditLogRepository fakeAuditLogRepository() {
            return new InMemoryIdentityRepositories.FakeAuditLogRepository();
        }

        /** Avoids opening a real JDBC connection when the repositories are in-memory doubles. */
        @Bean
        @Primary
        PlatformTransactionManager noOpTransactionManager() {
            return new AbstractPlatformTransactionManager() {
                @Override
                protected Object doGetTransaction() {
                    return new Object();
                }

                @Override
                protected void doBegin(Object transaction, TransactionDefinition definition) {
                }

                @Override
                protected void doCommit(DefaultTransactionStatus status) {
                }

                @Override
                protected void doRollback(DefaultTransactionStatus status) {
                }
            };
        }
    }
}
