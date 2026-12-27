package com.ielts.platform.business.writing.api;

import com.ielts.platform.business.identity.api.InMemoryIdentityRepositories;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.AuthErrorCodes;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AccessTokenService;
import com.ielts.platform.business.writing.domain.RuleBasedWritingReviewer;
import com.ielts.platform.business.writing.domain.WritingReviewRow;
import com.ielts.platform.business.writing.domain.WritingReviewStatus;
import com.ielts.platform.business.writing.domain.WritingTaskType;
import com.ielts.platform.business.writing.dto.WritingReportDto;
import com.ielts.platform.business.writing.repository.WritingReviewRepository;
import com.ielts.platform.business.writing.service.WritingReviewService;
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
import org.springframework.dao.DuplicateKeyException;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;
import tools.jackson.databind.ObjectMapper;

import java.math.BigDecimal;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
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

@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "app.writing.worker.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(WritingReviewAuthorizationTest.FakeWritingConfiguration.class)
class WritingReviewAuthorizationTest {

    private static final String CLIENT_IP = "203.0.113.90";
    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_A = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID STUDENT_B = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID UNKNOWN_ID = UUID.fromString("99999999-9999-4999-8999-999999999999");
    private static final String PROMPT = "Some people think that technology improves education.";

    private static final String ESSAY_ONE =
            "Nowadays many students study English every day because they want to enter a good "
                    + "university and find a better job. In my view, daily practice is the most "
                    + "effective way to improve writing skills. For example, learners can keep a "
                    + "short diary and review it carefully every week. Although some people prefer "
                    + "speaking practice, writing practice is also extremely useful for "
                    + "examinations. In conclusion, regular writing helps students organise ideas.";

    private static final String ESSAY_TWO =
            "Some people believe that technology improves education, while others worry that it "
                    + "weakens students attention. In my opinion, online tools are useful "
                    + "supplements rather than replacements for teachers. For instance, students "
                    + "can watch video lessons at their own pace and review difficult grammar "
                    + "points as often as they need. Although technology cannot replace face to "
                    + "face guidance, it makes practice more flexible. To sum up, technology "
                    + "should support teaching rather than take its place.";

    private static final String ESSAY_THREE =
            "Many cities are investing in public transport because private cars cause traffic "
                    + "and pollution. In my opinion, affordable buses and trains benefit the "
                    + "whole community. For example, a reliable metro line can reduce commuting "
                    + "times for thousands of workers. Although building new lines is expensive, "
                    + "the long term savings are considerable. In conclusion, governments should "
                    + "expand public transport before widening roads.";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private InMemoryWritingReviewStore store;

    @Autowired
    private InMemoryIdentityRepositories.FakeAuditLogRepository auditLogRepository;

    private final ObjectMapper objectMapper = new ObjectMapper();
    private final RuleBasedWritingReviewer reviewer = new RuleBasedWritingReviewer();

    @BeforeEach
    void resetStore() {
        store.clear();
        auditLogRepository.clear();
    }

    @Test
    void studentSubmitReturns202AndReviewIsPendingWithNoStore() throws Exception {
        MvcResult submit = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK2", PROMPT, ESSAY_ONE)))
                .andExpect(status().isAccepted())
                .andReturn();
        assertNoStore(submit);
        DocumentContext submitJson = JsonPath.parse(submit.getResponse().getContentAsString());
        String reviewId = submitJson.read("$.data.reviewId");
        assertThat(reviewId).isNotBlank();
        assertThat((String) submitJson.read("$.data.status")).isEqualTo("PENDING");
        assertThat(store.size()).isEqualTo(1);
        WritingReviewRow stored = store.get(UUID.fromString(reviewId));
        assertThat(stored.userId()).isEqualTo(STUDENT_A);
        assertThat(stored.essayHash()).hasSize(64);
        assertThat(stored.version()).isEqualTo(1);
        assertThat(stored.rootId()).isNull();
        assertThat(stored.nextAttemptAt()).isNotNull();

        MvcResult detail = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews/" + reviewId, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(detail);
        DocumentContext detailJson = JsonPath.parse(detail.getResponse().getContentAsString());
        assertThat((String) detailJson.read("$.data.id")).isEqualTo(reviewId);
        assertThat((String) detailJson.read("$.data.status")).isEqualTo("PENDING");
        assertThat((String) detailJson.read("$.data.taskType")).isEqualTo("TASK2");
        assertThat((Integer) detailJson.read("$.data.version")).isEqualTo(1);
        assertThat((Integer) detailJson.read("$.data.wordCount")).isGreaterThanOrEqualTo(30);
        Map<String, Object> detailData = detailJson.read("$.data");
        assertThat(detailData).containsKeys("rootId", "completedAt", "report");
        assertThat(detailData.get("rootId")).isNull();
        assertThat(detailData.get("completedAt")).isNull();
        assertThat(detailData.get("report")).isNull();
        assertThat((String) detailJson.read("$.data.createdAt")).endsWith("Z");
    }

    @Test
    void sameEssaySameVersionReturnsExistingReviewId() throws Exception {
        String body = submitBody("TASK2", PROMPT, ESSAY_ONE);

        MvcResult first = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT, body))
                .andExpect(status().isAccepted())
                .andReturn();
        MvcResult second = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT, body))
                .andExpect(status().isOk())
                .andReturn();

        String firstId = JsonPath.parse(first.getResponse().getContentAsString()).read("$.data.reviewId");
        DocumentContext secondJson = JsonPath.parse(second.getResponse().getContentAsString());
        assertThat((String) secondJson.read("$.data.reviewId")).isEqualTo(firstId);
        assertThat((String) secondJson.read("$.data.status")).isEqualTo("PENDING");
        assertNoStore(second);
        assertThat(store.size()).isEqualTo(1);
    }

    @Test
    void essayShorterThanThirtyWordsReturnsValidationError() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK2", PROMPT, "This essay is far too short to be reviewed.")))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, AuthErrorCodes.VALIDATION_ERROR, 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("essayText");
        assertThat(store.size()).isZero();
    }

    @Test
    void invalidTaskTypeReturnsValidationError() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK3", PROMPT, ESSAY_ONE)))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, AuthErrorCodes.VALIDATION_ERROR, 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("taskType");
        assertThat(store.size()).isZero();
    }

    @Test
    void blankPromptReturnsValidationError() throws Exception {
        MvcResult result = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK1", "   ", ESSAY_ONE)))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, AuthErrorCodes.VALIDATION_ERROR, 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("promptText");
        assertThat(store.size()).isZero();
    }

    @Test
    void foreignReviewIsReportedAs404WithoutLeakingExistence() throws Exception {
        MvcResult submit = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK2", PROMPT, ESSAY_ONE)))
                .andExpect(status().isAccepted())
                .andReturn();
        String reviewId = JsonPath.parse(submit.getResponse().getContentAsString())
                .read("$.data.reviewId");

        MvcResult foreignRead = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews/" + reviewId, STUDENT_B, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(foreignRead, "NOT_FOUND", 404);
        assertNoStore(foreignRead);

        MvcResult unknownRead = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews/" + UNKNOWN_ID, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(unknownRead, "NOT_FOUND", 404);

        MvcResult foreignRevise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + reviewId + "/revise",
                        STUDENT_B, UserRole.STUDENT, reviseBody(ESSAY_THREE)))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(foreignRevise, "NOT_FOUND", 404);

        MvcResult foreignComparison = mockMvc.perform(authenticatedGet(
                        "/api/v1/writing/reviews/" + reviewId + "/comparison",
                        STUDENT_B, UserRole.STUDENT))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(foreignComparison, "NOT_FOUND", 404);
        assertThat(store.size()).isEqualTo(1);
    }

    @Test
    void adminIsForbiddenAndAnonymousIsUnauthorizedOnWritingEndpoints() throws Exception {
        MvcResult submit = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT,
                        submitBody("TASK2", PROMPT, ESSAY_ONE)))
                .andExpect(status().isAccepted())
                .andReturn();
        String reviewId = JsonPath.parse(submit.getResponse().getContentAsString())
                .read("$.data.reviewId");

        MvcResult adminList = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews", ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat((String) JsonPath.parse(adminList.getResponse().getContentAsString())
                .read("$.error.code")).isEqualTo("FORBIDDEN");

        MvcResult adminDetail = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews/" + reviewId, ADMIN_ID, UserRole.ADMIN))
                .andExpect(status().isForbidden())
                .andReturn();
        assertThat(adminDetail.getResponse().getStatus()).isEqualTo(403);

        mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", ADMIN_ID, UserRole.ADMIN,
                        submitBody("TASK2", PROMPT, ESSAY_TWO)))
                .andExpect(status().isForbidden());

        MvcResult anonymous = mockMvc.perform(get("/api/v1/writing/reviews"))
                .andExpect(status().isUnauthorized())
                .andReturn();
        assertErrorEnvelope(anonymous, AuthErrorCodes.UNAUTHORIZED, 401);
        assertThat(store.size()).isEqualTo(1);
    }

    @Test
    void reviseCreatesChainedVersionAndSameVersionIsIdempotent() throws Exception {
        String firstId = submitAndGetId("TASK2", PROMPT, ESSAY_ONE, STUDENT_A);

        MvcResult revise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + firstId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_TWO)))
                .andExpect(status().isAccepted())
                .andReturn();
        assertNoStore(revise);
        DocumentContext reviseJson = JsonPath.parse(revise.getResponse().getContentAsString());
        String secondId = reviseJson.read("$.data.reviewId");
        assertThat((String) reviseJson.read("$.data.status")).isEqualTo("PENDING");
        assertThat(secondId).isNotEqualTo(firstId);
        assertThat(store.size()).isEqualTo(2);

        WritingReviewRow second = store.get(UUID.fromString(secondId));
        assertThat(second.userId()).isEqualTo(STUDENT_A);
        assertThat(second.version()).isEqualTo(2);
        assertThat(second.rootId()).isEqualTo(UUID.fromString(firstId));
        assertThat(second.taskType()).isEqualTo(WritingTaskType.TASK2);
        assertThat(second.promptText()).isEqualTo(PROMPT);

        MvcResult sameRevise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + firstId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_TWO)))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((String) JsonPath.parse(sameRevise.getResponse().getContentAsString())
                .read("$.data.reviewId")).isEqualTo(secondId);
        assertThat(store.size()).isEqualTo(2);

        MvcResult thirdRevise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + secondId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_THREE)))
                .andExpect(status().isAccepted())
                .andReturn();
        String thirdId = JsonPath.parse(thirdRevise.getResponse().getContentAsString())
                .read("$.data.reviewId");
        WritingReviewRow third = store.get(UUID.fromString(thirdId));
        assertThat(third.version()).isEqualTo(3);
        assertThat(third.rootId()).isEqualTo(UUID.fromString(firstId));
    }

    @Test
    void revisionWithUnchangedTextIsANewVersionRecord() throws Exception {
        String firstId = submitAndGetId("TASK2", PROMPT, ESSAY_ONE, STUDENT_A);

        MvcResult revise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + firstId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_ONE)))
                .andExpect(status().isAccepted())
                .andReturn();

        String secondId = JsonPath.parse(revise.getResponse().getContentAsString())
                .read("$.data.reviewId");
        assertThat(secondId).isNotEqualTo(firstId);
        WritingReviewRow second = store.get(UUID.fromString(secondId));
        assertThat(second.version()).isEqualTo(2);
        assertThat(second.essayHash()).isEqualTo(store.get(UUID.fromString(firstId)).essayHash());
        assertThat(store.size()).isEqualTo(2);
    }

    @Test
    void completedReviewDetailReturnsStructuredReportAndListShowsOverallEstimate() throws Exception {
        String reviewId = submitAndGetId("TASK2", PROMPT, ESSAY_TWO, STUDENT_A);
        store.complete(UUID.fromString(reviewId), objectMapper.writeValueAsString(
                reviewer.review(WritingTaskType.TASK2, PROMPT, ESSAY_TWO)));

        MvcResult detail = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews/" + reviewId, STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(detail);
        DocumentContext detailJson = JsonPath.parse(detail.getResponse().getContentAsString());
        assertThat((String) detailJson.read("$.data.status")).isEqualTo("COMPLETED");
        assertThat((String) detailJson.read("$.data.completedAt")).endsWith("Z");
        assertThat((String) detailJson.read("$.data.report.confidenceOrLimitations")).isNotBlank();
        assertThat((List<String>) detailJson.read("$.data.report.criteria[*].criterion"))
                .containsExactly(
                        "TASK_ACHIEVEMENT", "COHERENCE_COHESION", "LEXICAL_RESOURCE",
                        "GRAMMATICAL_RANGE_ACCURACY");
        assertThat((List<Object>) detailJson.read("$.data.report.languageExamples"))
                .hasSizeGreaterThanOrEqualTo(2);
        double overall = ((Number) detailJson.read("$.data.report.overallEstimate")).doubleValue();
        assertThat(overall).isBetween(3.0, 8.0);

        MvcResult list = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(list);
        DocumentContext listJson = JsonPath.parse(list.getResponse().getContentAsString());
        assertThat((List<Object>) listJson.read("$.data.items")).hasSize(1);
        assertThat((String) listJson.read("$.data.items[0].id")).isEqualTo(reviewId);
        assertThat((String) listJson.read("$.data.items[0].status")).isEqualTo("COMPLETED");
        assertThat(((Number) listJson.read("$.data.items[0].overallEstimate")).doubleValue())
                .isEqualTo(overall);
        Map<String, Object> item = listJson.read("$.data.items[0]");
        assertThat(item).containsKeys(
                "id", "status", "taskType", "wordCount", "version", "createdAt", "overallEstimate");
        assertThat(item.containsKey("report")).isFalse();
        assertThat(item.containsKey("essayText")).isFalse();
    }

    @Test
    void comparisonUsesPreviousCompletedVersionAndReturnsNullUntilThen() throws Exception {
        String firstId = submitAndGetId("TASK2", PROMPT, ESSAY_ONE, STUDENT_A);
        store.complete(UUID.fromString(firstId), objectMapper.writeValueAsString(
                reviewer.review(WritingTaskType.TASK2, PROMPT, ESSAY_ONE)));

        MvcResult revise = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + firstId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_TWO)))
                .andExpect(status().isAccepted())
                .andReturn();
        String secondId = JsonPath.parse(revise.getResponse().getContentAsString())
                .read("$.data.reviewId");

        MvcResult pendingComparison = mockMvc.perform(authenticatedGet(
                        "/api/v1/writing/reviews/" + secondId + "/comparison",
                        STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext pendingJson = JsonPath.parse(pendingComparison.getResponse().getContentAsString());
        Map<String, Object> pendingData = pendingJson.read("$.data");
        assertThat(pendingData).containsKeys("current", "previous", "deltas");
        assertThat(pendingData.get("current")).isNull();
        assertThat(pendingData.get("previous")).isNull();
        assertThat(pendingData.get("deltas")).isNull();

        store.complete(UUID.fromString(secondId), objectMapper.writeValueAsString(
                reviewer.review(WritingTaskType.TASK2, PROMPT, ESSAY_TWO)));

        MvcResult comparison = mockMvc.perform(authenticatedGet(
                        "/api/v1/writing/reviews/" + secondId + "/comparison",
                        STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertNoStore(comparison);
        DocumentContext json = JsonPath.parse(comparison.getResponse().getContentAsString());
        assertThat((Integer) json.read("$.data.current.version")).isEqualTo(2);
        assertThat((Integer) json.read("$.data.previous.version")).isEqualTo(1);
        double currentOverall = ((Number) json.read("$.data.current.overallEstimate")).doubleValue();
        double previousOverall = ((Number) json.read("$.data.previous.overallEstimate")).doubleValue();
        int currentWords = (Integer) json.read("$.data.current.wordCount");
        int previousWords = (Integer) json.read("$.data.previous.wordCount");
        double expectedOverallDelta = currentOverall - previousOverall;
        assertThat(((Number) json.read("$.data.deltas.overall")).doubleValue())
                .isBetween(expectedOverallDelta - 0.001, expectedOverallDelta + 0.001);
        assertThat((Integer) json.read("$.data.deltas.wordCount"))
                .isEqualTo(currentWords - previousWords);
        assertThat((List<String>) json.read("$.data.deltas.criteria[*].criterion"))
                .containsExactly(
                        "TASK_ACHIEVEMENT", "COHERENCE_COHESION", "LEXICAL_RESOURCE",
                        "GRAMMATICAL_RANGE_ACCURACY");
        assertThat((List<Object>) json.read("$.data.deltas.criteria[*].from"))
                .hasSize(4)
                .doesNotContainNull();
        assertThat((List<Object>) json.read("$.data.deltas.criteria[*].to")).hasSize(4);
    }

    @Test
    void listReturnsOwnReviewsAndValidatesLimit() throws Exception {
        submitAndGetId("TASK2", PROMPT, ESSAY_ONE, STUDENT_A);
        submitAndGetId("TASK2", PROMPT, ESSAY_TWO, STUDENT_A);
        String otherId = submitAndGetId("TASK2", PROMPT, ESSAY_THREE, STUDENT_B);

        MvcResult listA = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext listJson = JsonPath.parse(listA.getResponse().getContentAsString());
        List<String> ids = listJson.read("$.data.items[*].id");
        assertThat(ids).hasSize(2).doesNotContain(otherId);
        List<String> createdAt = listJson.read("$.data.items[*].createdAt");
        assertThat(createdAt).isSortedAccordingTo(Comparator.reverseOrder());

        MvcResult limited = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews?limit=1", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((List<Object>) JsonPath.parse(limited.getResponse().getContentAsString())
                .read("$.data.items")).hasSize(1);

        MvcResult clamped = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews?limit=500", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((List<Object>) JsonPath.parse(clamped.getResponse().getContentAsString())
                .read("$.data.items")).hasSize(2);

        MvcResult invalid = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews?limit=abc", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isBadRequest())
                .andReturn();
        DocumentContext invalidJson = assertErrorEnvelope(invalid, AuthErrorCodes.VALIDATION_ERROR, 400);
        assertThat((String) invalidJson.read("$.error.details[0].field")).isEqualTo("limit");

        MvcResult zero = mockMvc.perform(
                        authenticatedGet("/api/v1/writing/reviews?limit=0", STUDENT_A, UserRole.STUDENT))
                .andExpect(status().isBadRequest())
                .andReturn();
        assertErrorEnvelope(zero, AuthErrorCodes.VALIDATION_ERROR, 400);
    }

    @Test
    void submitAndReviseAreAuditedForTheCaller() throws Exception {
        String reviewId = submitAndGetId("TASK2", PROMPT, ESSAY_ONE, STUDENT_A);
        assertThat(auditLogRepository.entries())
                .extracting(AuditEntry::action)
                .containsExactly(WritingReviewService.ACTION_SUBMIT);
        AuditEntry submitEntry = auditLogRepository.entries().get(0);
        assertThat(submitEntry.actorUserId()).isEqualTo(STUDENT_A);
        assertThat(submitEntry.actorRole()).isEqualTo("STUDENT");
        assertThat(submitEntry.ipAddress()).isEqualTo(CLIENT_IP);

        mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews/" + reviewId + "/revise",
                        STUDENT_A, UserRole.STUDENT, reviseBody(ESSAY_TWO)))
                .andExpect(status().isAccepted());

        assertThat(auditLogRepository.entries())
                .extracting(AuditEntry::action)
                .containsExactly(WritingReviewService.ACTION_SUBMIT, WritingReviewService.ACTION_REVISE);
    }

    // HELPERS

    private String submitBody(String taskType, String prompt, String essay) {
        return objectMapper.writeValueAsString(
                Map.of("taskType", taskType, "promptText", prompt, "essayText", essay));
    }

    private String reviseBody(String essay) {
        return objectMapper.writeValueAsString(Map.of("essayText", essay));
    }

    private String submitAndGetId(String taskType, String prompt, String essay, UUID userId)
            throws Exception {
        MvcResult submit = mockMvc.perform(authenticatedPost(
                        "/api/v1/writing/reviews", userId, UserRole.STUDENT,
                        submitBody(taskType, prompt, essay)))
                .andExpect(status().isAccepted())
                .andReturn();
        return JsonPath.parse(submit.getResponse().getContentAsString()).read("$.data.reviewId");
    }

    private MockHttpServletRequestBuilder authenticatedGet(String path, UUID userId, UserRole role) {
        return get(path)
                .header(HttpHeaders.AUTHORIZATION, bearer(userId, role))
                .header("X-Forwarded-For", CLIENT_IP);
    }

    private MockHttpServletRequestBuilder authenticatedPost(
            String path, UUID userId, UserRole role, String body) {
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

    /**
     * In-memory double of the writing-review port, emulating the unique essay constraint, the
     * ownership scoping and the conditional worker state transitions of the SQL mapper.
     */
    static final class InMemoryWritingReviewStore implements WritingReviewRepository {

        private final ConcurrentHashMap<UUID, WritingReviewRow> rows = new ConcurrentHashMap<>();

        void clear() {
            rows.clear();
        }

        int size() {
            return rows.size();
        }

        WritingReviewRow get(UUID id) {
            WritingReviewRow row = rows.get(id);
            if (row == null) {
                throw new AssertionError("Writing review not found: " + id);
            }
            return row;
        }

        void complete(UUID id, String reportJson) {
            WritingReviewRow current = get(id);
            Instant completedAt = Instant.now().truncatedTo(ChronoUnit.MILLIS);
            rows.put(id, copyWithStatus(
                    current, WritingReviewStatus.COMPLETED, current.attemptCount(),
                    current.nextAttemptAt(), reportJson, null, "rule-based-v1", "v1",
                    completedAt, completedAt));
        }

        @Override
        public void insert(WritingReviewRow row) {
            synchronized (rows) {
                boolean duplicate = rows.values().stream()
                        .anyMatch(existing -> existing.userId().equals(row.userId())
                                && existing.essayHash().equals(row.essayHash())
                                && existing.version() == row.version());
                if (duplicate) {
                    throw new DuplicateKeyException(
                            "Unique index uk_writing_reviews_user_hash_version");
                }
                rows.put(row.id(), row);
            }
        }

        @Override
        public Optional<WritingReviewRow> findByIdAndUserId(UUID id, UUID userId) {
            WritingReviewRow row = rows.get(id);
            return row == null || !row.userId().equals(userId) ? Optional.empty() : Optional.of(row);
        }

        @Override
        public Optional<WritingReviewRow> findByUserHashAndVersion(
                UUID userId, String essayHash, int version) {
            return rows.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> row.essayHash().equals(essayHash))
                    .filter(row -> row.version() == version)
                    .findFirst();
        }

        @Override
        public List<WritingReviewRow> findRecentByUserId(UUID userId, int limit) {
            return rows.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .sorted(Comparator.comparing(WritingReviewRow::createdAt)
                            .thenComparing(WritingReviewRow::id)
                            .reversed())
                    .limit(limit)
                    .toList();
        }

        @Override
        public Optional<WritingReviewRow> findCompletedByRootAndVersion(
                UUID userId, UUID rootId, int version) {
            return rows.values().stream()
                    .filter(row -> row.userId().equals(userId))
                    .filter(row -> row.status() == WritingReviewStatus.COMPLETED)
                    .filter(row -> row.version() == version)
                    .filter(row -> rootId.equals(row.rootId()) || row.id().equals(rootId))
                    .findFirst();
        }

        @Override
        public List<WritingReviewRow> findPending(Instant now, int limit) {
            return rows.values().stream()
                    .filter(row -> row.status() == WritingReviewStatus.PENDING)
                    .filter(row -> row.nextAttemptAt() == null || !row.nextAttemptAt().isAfter(now))
                    .sorted(Comparator.comparing(WritingReviewRow::createdAt)
                            .thenComparing(WritingReviewRow::id))
                    .limit(limit)
                    .toList();
        }

        @Override
        public int claimPending(UUID id, Instant now) {
            synchronized (rows) {
                WritingReviewRow current = rows.get(id);
                if (current == null || current.status() != WritingReviewStatus.PENDING) {
                    return 0;
                }
                rows.put(id, copyWithStatus(
                        current, WritingReviewStatus.PROCESSING, current.attemptCount() + 1,
                        current.nextAttemptAt(), current.reportJson(), current.errorMessage(),
                        current.modelId(), current.rubricVersion(), now, current.completedAt()));
                return 1;
            }
        }

        @Override
        public int markCompleted(
                UUID id, String reportJson, String modelId, String rubricVersion, Instant completedAt) {
            synchronized (rows) {
                WritingReviewRow current = rows.get(id);
                if (current == null || current.status() != WritingReviewStatus.PROCESSING) {
                    return 0;
                }
                rows.put(id, copyWithStatus(
                        current, WritingReviewStatus.COMPLETED, current.attemptCount(),
                        current.nextAttemptAt(), reportJson, null, modelId, rubricVersion,
                        completedAt, completedAt));
                return 1;
            }
        }

        @Override
        public int markRetry(UUID id, Instant nextAttemptAt, Instant updatedAt) {
            synchronized (rows) {
                WritingReviewRow current = rows.get(id);
                if (current == null || current.status() != WritingReviewStatus.PROCESSING) {
                    return 0;
                }
                rows.put(id, copyWithStatus(
                        current, WritingReviewStatus.PENDING, current.attemptCount(),
                        nextAttemptAt, current.reportJson(), current.errorMessage(),
                        current.modelId(), current.rubricVersion(), updatedAt, current.completedAt()));
                return 1;
            }
        }

        @Override
        public int markFailed(UUID id, String errorMessage, Instant updatedAt) {
            synchronized (rows) {
                WritingReviewRow current = rows.get(id);
                if (current == null || current.status() != WritingReviewStatus.PROCESSING) {
                    return 0;
                }
                rows.put(id, copyWithStatus(
                        current, WritingReviewStatus.FAILED, current.attemptCount(),
                        current.nextAttemptAt(), current.reportJson(), errorMessage,
                        current.modelId(), current.rubricVersion(), updatedAt, current.completedAt()));
                return 1;
            }
        }

        private static WritingReviewRow copyWithStatus(
                WritingReviewRow row,
                WritingReviewStatus status,
                int attemptCount,
                Instant nextAttemptAt,
                String reportJson,
                String errorMessage,
                String modelId,
                String rubricVersion,
                Instant updatedAt,
                Instant completedAt
        ) {
            return new WritingReviewRow(
                    row.id(), row.userId(), row.sessionId(), row.questionId(), row.taskType(),
                    row.promptText(), row.essayText(), row.essayHash(), row.wordCount(), status,
                    attemptCount, nextAttemptAt, row.rootId(), row.version(), reportJson,
                    errorMessage, modelId, rubricVersion, row.createdAt(), updatedAt, completedAt);
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeWritingConfiguration {

        @Bean
        @Primary
        InMemoryWritingReviewStore inMemoryWritingReviewStore() {
            return new InMemoryWritingReviewStore();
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
