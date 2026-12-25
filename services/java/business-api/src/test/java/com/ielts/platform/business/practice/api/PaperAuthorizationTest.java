package com.ielts.platform.business.practice.api;

import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.identity.api.InMemoryIdentityRepositories;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AccessTokenService;
import com.ielts.platform.business.practice.domain.ExamModule;
import com.ielts.platform.business.practice.domain.ExamPaperRow;
import com.ielts.platform.business.practice.domain.PaperLicenseStatus;
import com.ielts.platform.business.practice.domain.PaperPartRow;
import com.ielts.platform.business.practice.domain.PaperQuestionRow;
import com.ielts.platform.business.practice.domain.PaperSessionProgressRow;
import com.ielts.platform.business.practice.domain.PaperSkillSummaryRow;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeErrorCodes;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.PracticeSessionStatus;
import com.ielts.platform.business.practice.domain.PracticeSkill;
import com.ielts.platform.business.practice.domain.QuestionType;
import com.ielts.platform.business.practice.repository.PaperRepository;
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
import java.util.LinkedHashMap;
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
 * HTTP-level access control of the T30 whole-paper mock exam endpoints: real security filter chain,
 * method security, MockMvc and in-memory repositories (no database or Redis connection).
 */
@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(PaperAuthorizationTest.FakePaperConfiguration.class)
class PaperAuthorizationTest {

    private static final String CLIENT_IP = "203.0.113.88";
    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_A = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID STUDENT_B = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID PAPER_ID = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID PART_ID = UUID.fromString("55555555-5555-4555-8555-555555555555");
    private static final UUID QUESTION_ID = UUID.fromString("66666666-6666-4666-8666-666666666666");
    private static final UUID SESSION_A_ID = UUID.fromString("77777777-7777-4777-8777-777777777777");
    private static final UUID SESSION_B_ID = UUID.fromString("88888888-8888-4888-8888-888888888888");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private InMemoryPaperRepository fakePapers;

    @BeforeEach
    void resetState() {
        fakePapers.clear();
    }

    @Test
    void studentAccessingAdminPapersReturns403() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedGet("/api/v1/admin/papers", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelope(result, AdminErrorCodes.FORBIDDEN, 403);
        assertNoStore(result);
    }

    @Test
    void adminAccessingStudentPapersReturns403() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedGet("/api/v1/papers", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelope(result, AdminErrorCodes.FORBIDDEN, 403);
        assertNoStore(result);
    }

    @Test
    void studentListingPapersReturns200WithNoStore() throws Exception {
        seedPaper();
        MvcResult result = mockMvc.perform(authenticatedGet("/api/v1/papers", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();

        assertNoStore(result);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        assertThat((String) json.read("$.data.items[0].id")).isEqualTo(PAPER_ID.toString());
        assertThat((String) json.read("$.data.items[0].skills[0].skill")).isEqualTo("LISTENING");
        assertThat((Integer) json.read("$.data.items[0].skills[0].questionCount")).isEqualTo(1);
    }

    @Test
    void readingAnotherStudentsPaperSessionReturns404() throws Exception {
        seedPaper();
        fakePapers.seedSession(new PracticeSessionRow(
                SESSION_B_ID, STUDENT_B, null, PracticeSessionStatus.IN_PROGRESS,
                1, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400));

        MvcResult result = mockMvc.perform(authenticatedGet(
                        "/api/v1/paper-sessions/" + SESSION_B_ID, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();

        assertErrorEnvelope(result, PracticeErrorCodes.SESSION_NOT_FOUND, 404);
        assertNoStore(result);
    }

    @Test
    void readingResultOfUnsubmittedPaperSessionReturns409() throws Exception {
        seedPaper();
        fakePapers.seedSession(new PracticeSessionRow(
                SESSION_A_ID, STUDENT_A, null, PracticeSessionStatus.IN_PROGRESS,
                1, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400));

        MvcResult result = mockMvc.perform(authenticatedGet(
                        "/api/v1/paper-sessions/" + SESSION_A_ID + "/result", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isConflict())
                .andReturn();

        assertErrorEnvelope(result, PracticeErrorCodes.SESSION_NOT_SUBMITTED, 409);
        assertNoStore(result);
    }

    @Test
    void submittingAnAlreadySubmittedPaperSessionReturns409() throws Exception {
        seedPaper();
        fakePapers.seedSession(new PracticeSessionRow(
                SESSION_A_ID, STUDENT_A, null, PracticeSessionStatus.IN_PROGRESS,
                1, null, null, Instant.parse("2026-12-24T08:00:00Z"), null,
                PAPER_ID, "LISTENING", 2400));

        mockMvc.perform(authenticatedPost(
                        "/api/v1/paper-sessions/" + SESSION_A_ID + "/submit", STUDENT_A, UserRole.STUDENT, "{}"))
                .andExpect(status().isOk());

        MvcResult conflict = mockMvc.perform(authenticatedPost(
                        "/api/v1/paper-sessions/" + SESSION_A_ID + "/submit", STUDENT_A, UserRole.STUDENT, "{}"))
                .andExpect(status().isConflict())
                .andReturn();

        assertErrorEnvelope(conflict, PracticeErrorCodes.SESSION_ALREADY_SUBMITTED, 409);
        assertNoStore(conflict);
        assertThat(fakePapers.answersOf(SESSION_A_ID)).hasSize(1);
    }

    // --- helpers ---

    private void seedPaper() {
        fakePapers.seedPaper(new ExamPaperRow(
                PAPER_ID, "Cambridge 18 Test 1", ExamModule.ACADEMIC, PaperLicenseStatus.UNRATED,
                null, null, Instant.parse("2026-12-24T08:00:00Z")));
        fakePapers.seedPart(new PaperPartRow(
                PART_ID, PAPER_ID, PracticeSkill.LISTENING, 1, "Part 1", "Library enquiry",
                "B1", "Questions 1", null, "/audio/part1.mp3", 2400));
        fakePapers.seedQuestion(new PaperQuestionRow(
                QUESTION_ID, PART_ID, 1, 1, QuestionType.SINGLE_CHOICE,
                "{\"prompt\":\"Question 1\",\"options\":[\"A\",\"B\"]}",
                "{\"value\":\"A\"}", "{\"text\":\"Because.\"}"));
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

    /** In-memory paper repository double emulating user-scoped reads and conditional submit. */
    static final class InMemoryPaperRepository implements PaperRepository {

        private final Map<UUID, ExamPaperRow> papers = new LinkedHashMap<>();
        private final Map<UUID, PaperPartRow> parts = new LinkedHashMap<>();
        private final Map<UUID, PaperQuestionRow> questions = new LinkedHashMap<>();
        private final ConcurrentHashMap<UUID, PracticeSessionRow> sessions = new ConcurrentHashMap<>();
        private final ConcurrentHashMap<String, PracticeAnswerRow> answers = new ConcurrentHashMap<>();

        void clear() {
            papers.clear();
            parts.clear();
            questions.clear();
            sessions.clear();
            answers.clear();
        }

        void seedPaper(ExamPaperRow paper) {
            papers.put(paper.id(), paper);
        }

        void seedPart(PaperPartRow part) {
            parts.put(part.id(), part);
        }

        void seedQuestion(PaperQuestionRow question) {
            questions.put(question.id(), question);
        }

        void seedSession(PracticeSessionRow session) {
            sessions.put(session.id(), session);
        }

        List<PracticeAnswerRow> answersOf(UUID sessionId) {
            return answers.values().stream()
                    .filter(answer -> answer.sessionId().equals(sessionId))
                    .toList();
        }

        @Override
        public List<PaperSessionProgressRow> findPaperSessionProgress(UUID userId) {
            return List.of();
        }

        @Override
        public List<ExamPaperRow> findPapersWithParts() {
            return List.copyOf(papers.values());
        }

        @Override
        public List<PaperSkillSummaryRow> findSkillSummaries(List<UUID> paperIds) {
            List<PaperSkillSummaryRow> summaries = new ArrayList<>();
            for (UUID paperId : paperIds) {
                for (PracticeSkill skill : PracticeSkill.values()) {
                    List<PaperPartRow> skillParts = parts.values().stream()
                            .filter(part -> part.paperId().equals(paperId) && part.skill() == skill)
                            .toList();
                    if (skillParts.isEmpty()) {
                        continue;
                    }
                    int questionCount = questionsOf(paperId, skill).size();
                    Integer maxDuration = skillParts.stream()
                            .map(PaperPartRow::durationSeconds)
                            .filter(duration -> duration != null)
                            .max(Integer::compareTo)
                            .orElse(null);
                    summaries.add(new PaperSkillSummaryRow(
                            paperId, skill, questionCount, skillParts.size(), maxDuration));
                }
            }
            return summaries;
        }

        @Override
        public Optional<ExamPaperRow> findPaper(UUID paperId) {
            return Optional.ofNullable(papers.get(paperId));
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
        public Optional<PracticeSessionRow> findInProgressSession(UUID userId, UUID paperId, String skill) {
            return sessions.values().stream()
                    .filter(session -> session.userId().equals(userId)
                            && paperId.equals(session.paperId())
                            && skill.equals(session.skill())
                            && session.status() == PracticeSessionStatus.IN_PROGRESS)
                    .findFirst();
        }

        @Override
        public List<PaperPartRow> findParts(UUID paperId, String skill) {
            return parts.values().stream()
                    .filter(part -> part.paperId().equals(paperId) && part.skill().name().equals(skill))
                    .sorted((a, b) -> Integer.compare(a.partOrder(), b.partOrder()))
                    .toList();
        }

        @Override
        public List<PaperQuestionRow> findQuestions(UUID paperId, String skill) {
            return questionsOf(paperId, PracticeSkill.valueOf(skill));
        }

        @Override
        public Integer findMaxPartDuration(UUID paperId, String skill) {
            return findParts(paperId, skill).stream()
                    .map(PaperPartRow::durationSeconds)
                    .filter(duration -> duration != null)
                    .max(Integer::compareTo)
                    .orElse(null);
        }

        @Override
        public void createSession(PracticeSessionRow session) {
            sessions.put(session.id(), session);
        }

        @Override
        public List<PracticeAnswerRow> findAnswers(UUID sessionId) {
            return answersOf(sessionId);
        }

        @Override
        public void upsertAnswer(UUID sessionId, UUID questionId, String answerJson, Boolean isCorrect, Instant now) {
            String key = sessionId + "|" + questionId;
            answers.put(key, new PracticeAnswerRow(
                    UUID.randomUUID(), sessionId, questionId, answerJson, isCorrect, now));
        }

        @Override
        public int markSubmitted(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds, Instant submittedAt) {
            PracticeSessionRow current = findSession(sessionId, userId).orElse(null);
            if (current == null || current.status() != PracticeSessionStatus.IN_PROGRESS) {
                return 0;
            }
            sessions.put(sessionId, new PracticeSessionRow(
                    current.id(), current.userId(), current.questionSetId(), PracticeSessionStatus.SUBMITTED,
                    current.totalQuestions(), correctCount, elapsedSeconds,
                    current.startedAt(), submittedAt,
                    current.paperId(), current.skill(), current.timeLimitSeconds()));
            return 1;
        }

        private List<PaperQuestionRow> questionsOf(UUID paperId, PracticeSkill skill) {
            List<UUID> partIds = findParts(paperId, skill.name()).stream().map(PaperPartRow::id).toList();
            return questions.values().stream()
                    .filter(question -> partIds.contains(question.questionSetId()))
                    .sorted((a, b) -> Integer.compare(a.seq(), b.seq()))
                    .toList();
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakePaperConfiguration {

        @Bean
        @Primary
        InMemoryPaperRepository inMemoryPaperRepository() {
            return new InMemoryPaperRepository();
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
