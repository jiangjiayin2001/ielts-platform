package com.ielts.platform.business.admin.api;

import com.ielts.platform.business.admin.config.AdminProperties;
import com.ielts.platform.business.admin.domain.AdminStudentRecord;
import com.ielts.platform.business.admin.domain.StudentStatus;
import com.ielts.platform.business.admin.service.AdminStudentService;
import com.ielts.platform.business.identity.api.InMemoryIdentityRepositories;
import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.RefreshTokenRecord;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.AccessTokenService;
import com.ielts.platform.business.practice.domain.PracticeAnswerRow;
import com.ielts.platform.business.practice.domain.PracticeHistoryRow;
import com.ielts.platform.business.practice.domain.PracticeSessionRow;
import com.ielts.platform.business.practice.domain.QuestionRow;
import com.ielts.platform.business.practice.domain.QuestionSetProgressRow;
import com.ielts.platform.business.practice.domain.QuestionSetRow;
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

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.regex.Pattern;

import static org.assertj.core.api.Assertions.assertThat;
import static org.hamcrest.Matchers.containsString;
import static org.hamcrest.Matchers.not;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.patch;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end admin student management tests (T11 / D17): real security filter chain, method
 * security, MockMvc and in-memory repositories. No database or Redis connection is opened.
 */
@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(AdminStudentApiMockMvcTest.FakeRepositoryConfiguration.class)
class AdminStudentApiMockMvcTest {

    private static final String CLIENT_IP = "203.0.113.77";
    private static final UUID ADMIN_ID = UUID.fromString("11111111-1111-4111-8111-111111111111");
    private static final UUID STUDENT_1 = UUID.fromString("22222222-2222-4222-8222-222222222222");
    private static final UUID STUDENT_2 = UUID.fromString("33333333-3333-4333-8333-333333333333");
    private static final UUID STUDENT_3 = UUID.fromString("44444444-4444-4444-8444-444444444444");
    private static final UUID UNKNOWN_ID = UUID.fromString("99999999-9999-4999-8999-999999999999");
    private static final String EMAIL_1 = "learner@example.com";
    private static final String EMAIL_2 = "alice@example.com";
    private static final String EMAIL_3 = "bob@example.org";
    private static final String MASKED_1 = "l***@example.com";
    private static final String MASKED_2 = "a***@example.com";
    private static final String MASKED_3 = "b***@example.org";
    private static final Pattern UTC_SECONDS = Pattern.compile("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}Z$");
    private static final Pattern CSV_FILENAME = Pattern.compile(
            "^attachment; filename=\"students-\\d{8}T\\d{6}Z\\.csv\"$");

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private AccessTokenService accessTokenService;

    @Autowired
    private AdminProperties adminProperties;

    @Autowired
    private InMemoryIdentityRepositories.FakeIdentityUserRepository fakeUsers;

    @Autowired
    private InMemoryIdentityRepositories.FakeRefreshTokenRepository fakeTokens;

    @Autowired
    private InMemoryIdentityRepositories.FakeAuditLogRepository fakeAudit;

    @Autowired
    private InMemoryAdminStudentRepository fakeStudents;

    @Autowired
    private FakePracticeRepository fakePractice;

    private String adminBearer;

    @BeforeEach
    void resetState() {
        fakeUsers.clear();
        fakeTokens.clear();
        fakeAudit.clear();
        fakeStudents.clear();
        fakePractice.clear();
        adminProperties.getPageSize().setDefault(20);
        adminProperties.getPageSize().setMax(100);
        adminProperties.getExport().setMaxRows(5000);
        adminBearer = bearer(ADMIN_ID, UserRole.ADMIN);
    }

    // --- authorization ---

    @Test
    void studentRoleIsForbiddenOnAdminQuestionSetEndpoints() throws Exception {
        String studentBearer = bearer(STUDENT_1, UserRole.STUDENT);

        mockMvc.perform(get("/api/v1/admin/question-sets")
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isForbidden());
        mockMvc.perform(patch("/api/v1/admin/question-sets/" + UUID.randomUUID())
                        .header(HttpHeaders.AUTHORIZATION, studentBearer)
                        .header("X-Forwarded-For", CLIENT_IP)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"title\":\"x\"}"))
                .andExpect(status().isForbidden());
    }

    @Test
    void studentRoleIsForbiddenOnAllAdminEndpoints() throws Exception {
        String studentBearer = bearer(STUDENT_1, UserRole.STUDENT);
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);

        for (MockHttpServletRequestBuilder request : adminRequests()) {
            MvcResult result = mockMvc.perform(request
                            .header(HttpHeaders.AUTHORIZATION, studentBearer)
                            .header("X-Forwarded-For", CLIENT_IP))
                    .andExpect(status().isForbidden())
                    .andReturn();
            assertErrorEnvelope(result, "FORBIDDEN", 403);
            assertNoStore(result);
        }
        assertThat(fakeAudit.entries()).isEmpty();
    }

    @Test
    void anonymousIsUnauthorizedOnAllAdminEndpoints() throws Exception {
        for (MockHttpServletRequestBuilder request : adminRequests()) {
            MvcResult result = mockMvc.perform(request.header("X-Forwarded-For", CLIENT_IP))
                    .andExpect(status().isUnauthorized())
                    .andReturn();
            assertErrorEnvelope(result, "UNAUTHORIZED", 401);
            assertNoStore(result);
        }
        assertThat(fakeAudit.entries()).isEmpty();
    }

    @Test
    void deleteEndpointDoesNotExistForAdmins() throws Exception {
        MvcResult result = mockMvc.perform(
                        org.springframework.test.web.servlet.request.MockMvcRequestBuilders
                                .delete("/api/v1/admin/students/" + STUDENT_1)
                                .header(HttpHeaders.AUTHORIZATION, adminBearer)
                                .header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isMethodNotAllowed())
                .andReturn();
        assertErrorEnvelope(result, "METHOD_NOT_ALLOWED", 405);
        assertNoStore(result);
    }

    // --- list ---

    @Test
    void listReturnsMaskedPagedStudentsSortedByCreatedAtDescending() throws Exception {
        Instant base = Instant.parse("2026-12-20T08:00:00Z");
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, base, null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.ACTIVE, base.plusSeconds(60), base.plusSeconds(3600));
        seedStudent(STUDENT_3, EMAIL_3, "Bob", StudentStatus.SUSPENDED, base.plusSeconds(120), null);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students")
                        .param("page", "0").param("size", "2"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().string(not(containsString(EMAIL_1))))
                .andExpect(content().string(not(containsString(EMAIL_2))))
                .andExpect(content().string(not(containsString(EMAIL_3))))
                .andExpect(content().string(not(containsString("\"email\":"))))
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((int) json.read("$.data.page.page")).isZero();
        assertThat((int) json.read("$.data.page.size")).isEqualTo(2);
        assertThat((int) json.read("$.data.page.totalElements")).isEqualTo(3);
        assertThat((int) json.read("$.data.page.totalPages")).isEqualTo(2);
        List<String> ids = json.read("$.data.items[*].id");
        assertThat(ids).containsExactly(STUDENT_3.toString(), STUDENT_2.toString());

        assertThat((String) json.read("$.data.items[0].emailMasked")).isEqualTo(MASKED_3);
        assertThat((String) json.read("$.data.items[0].displayName")).isEqualTo("Bob");
        assertThat((String) json.read("$.data.items[0].status")).isEqualTo("SUSPENDED");
        assertThat((String) json.read("$.data.items[0].role")).isEqualTo("STUDENT");
        assertThat((String) json.read("$.data.items[0].createdAt")).matches(UTC_SECONDS);
        assertThat((String) json.read("$.data.items[1].emailMasked")).isEqualTo(MASKED_2);
        assertThat((String) json.read("$.data.items[1].lastLoginAt")).matches(UTC_SECONDS);
        assertThat(result.getResponse().getContentAsString()).doesNotContain("\"lastLoginAt\":null");

        MvcResult secondPage = mockMvc.perform(adminGet("/api/v1/admin/students")
                        .param("page", "1").param("size", "2"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext page2 = assertSuccessEnvelope(secondPage);
        List<String> page2Ids = page2.read("$.data.items[*].id");
        assertThat(page2Ids).containsExactly(STUDENT_1.toString());
        assertThat(secondPage.getResponse().getContentAsString()).doesNotContain("lastLoginAt");

        assertThat(fakeAudit.entries()).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_LIST);
            assertThat(entry.targetUserId()).isNull();
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
        });
    }

    @Test
    void listDefaultsToConfiguredPageSizeAndClampsValuesAboveMax() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);

        MvcResult defaults = mockMvc.perform(adminGet("/api/v1/admin/students"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext defaultJson = assertSuccessEnvelope(defaults);
        assertThat((int) defaultJson.read("$.data.page.page")).isZero();
        assertThat((int) defaultJson.read("$.data.page.size")).isEqualTo(20);

        MvcResult capped = mockMvc.perform(adminGet("/api/v1/admin/students").param("size", "500"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext cappedJson = assertSuccessEnvelope(capped);
        assertThat((int) cappedJson.read("$.data.page.size")).isEqualTo(100);

        // Configuration-driven cap: changing max to 5 clamps a requested size of 50 down to 5.
        adminProperties.getPageSize().setMax(5);
        MvcResult clamped = mockMvc.perform(adminGet("/api/v1/admin/students").param("size", "50"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext clampedJson = assertSuccessEnvelope(clamped);
        assertThat((int) clampedJson.read("$.data.page.size")).isEqualTo(5);
        assertThat((int) clampedJson.read("$.data.page.totalElements")).isEqualTo(1);
    }

    @Test
    void listRejectsInvalidPagingStatusAndSortWith400() throws Exception {
        assertValidationError(adminGet("/api/v1/admin/students").param("sort", "email"), "sort");
        assertValidationError(adminGet("/api/v1/admin/students").param("sort", "created_at"), "sort");
        assertValidationError(adminGet("/api/v1/admin/students").param("sort", "createdAt;DROP TABLE users"), "sort");
        assertValidationError(adminGet("/api/v1/admin/students").param("page", "-1"), "page");
        assertValidationError(adminGet("/api/v1/admin/students").param("size", "0"), "size");
        assertValidationError(adminGet("/api/v1/admin/students").param("status", "DISABLED"), "status");
        assertValidationError(adminGet("/api/v1/admin/students").param("query", "x".repeat(101)), "query");

        assertThat(fakeAudit.entries())
                .hasSize(7)
                .allSatisfy(entry -> {
                    assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_LIST);
                    assertThat(entry.targetUserId()).isNull();
                    assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_FAILURE);
                });
    }

    @Test
    void listQueryWildcardsAreEscapedAndMatchLiterally() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_3, EMAIL_3, "Bob", StudentStatus.ACTIVE, now, null);

        // A bare % or _ must not act as a wildcard that matches every row.
        assertThat(totalFor("query", "%")).isZero();
        assertThat(totalFor("query", "_")).isZero();
        assertThat(totalFor("query", "\\")).isZero();
        assertThat(totalFor("query", "%@%")).isZero();

        // Case-insensitive literal match still works.
        MvcResult matched = mockMvc.perform(adminGet("/api/v1/admin/students").param("query", "LEARNER"))
                .andExpect(status().isOk()).andReturn();
        DocumentContext matchedJson = assertSuccessEnvelope(matched);
        assertThat((int) matchedJson.read("$.data.page.totalElements")).isEqualTo(1);
        assertThat((String) matchedJson.read("$.data.items[0].emailMasked")).isEqualTo(MASKED_1);
        assertThat(matched.getResponse().getContentAsString()).doesNotContain(EMAIL_1);

        // Matching on the masked email form (contract: "masked email or display name").
        assertThat(totalFor("query", MASKED_1)).isEqualTo(1);
    }

    @Test
    void listStatusFilterReturnsOnlyMatchingRows() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.SUSPENDED, now, null);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students").param("status", "SUSPENDED"))
                .andExpect(status().isOk()).andReturn();
        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((int) json.read("$.data.page.totalElements")).isEqualTo(1);
        assertThat((String) json.read("$.data.items[0].id")).isEqualTo(STUDENT_2.toString());
        assertThat((String) json.read("$.data.items[0].status")).isEqualTo("SUSPENDED");
    }

    @Test
    void listSupportsWhitelistedSortOptions() throws Exception {
        Instant base = Instant.parse("2026-12-20T08:00:00Z");
        seedStudent(STUDENT_1, EMAIL_1, "Zeta", StudentStatus.ACTIVE, base, base.plusSeconds(10));
        seedStudent(STUDENT_2, EMAIL_2, "alpha", StudentStatus.ACTIVE, base.plusSeconds(60), null);
        seedStudent(STUDENT_3, EMAIL_3, "Mike", StudentStatus.ACTIVE, base.plusSeconds(120), base.plusSeconds(500));

        assertThat(idsFor("/api/v1/admin/students", "displayName"))
                .containsExactly(STUDENT_2.toString(), STUDENT_3.toString(), STUDENT_1.toString());
        assertThat(idsFor("/api/v1/admin/students", "-displayName"))
                .containsExactly(STUDENT_1.toString(), STUDENT_3.toString(), STUDENT_2.toString());
        assertThat(idsFor("/api/v1/admin/students", "createdAt"))
                .containsExactly(STUDENT_1.toString(), STUDENT_2.toString(), STUDENT_3.toString());
        // NULL last_login_at sorts lowest (first on ASC, last on DESC), matching MySQL.
        assertThat(idsFor("/api/v1/admin/students", "lastLoginAt"))
                .containsExactly(STUDENT_2.toString(), STUDENT_1.toString(), STUDENT_3.toString());
        assertThat(idsFor("/api/v1/admin/students", "-lastLoginAt"))
                .containsExactly(STUDENT_3.toString(), STUDENT_1.toString(), STUDENT_2.toString());
    }

    // --- detail ---

    @Test
    void detailReturnsMaskedStudentWithActiveSessionCount() throws Exception {
        Instant created = Instant.parse("2026-12-20T08:00:00Z");
        Instant lastLogin = Instant.parse("2026-12-24T09:30:00Z");
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, created, lastLogin, 2);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/" + STUDENT_1))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().string(not(containsString(EMAIL_1))))
                .andExpect(content().string(not(containsString("\"email\":"))))
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.student.id")).isEqualTo(STUDENT_1.toString());
        assertThat((String) json.read("$.data.student.emailMasked")).isEqualTo(MASKED_1);
        assertThat((String) json.read("$.data.student.displayName")).isEqualTo("Learner");
        assertThat((String) json.read("$.data.student.status")).isEqualTo("ACTIVE");
        assertThat((String) json.read("$.data.student.role")).isEqualTo("STUDENT");
        assertThat((String) json.read("$.data.student.timezone")).isEqualTo("Asia/Shanghai");
        assertThat((String) json.read("$.data.student.locale")).isEqualTo("zh-CN");
        assertThat((String) json.read("$.data.student.createdAt")).isEqualTo("2026-12-20T08:00:00Z");
        assertThat((String) json.read("$.data.student.lastLoginAt")).isEqualTo("2026-12-24T09:30:00Z");
        assertThat((int) json.read("$.data.student.activeSessionCount")).isEqualTo(2);

        assertSingleAudit(AdminStudentService.ACTION_VIEW, STUDENT_1, AuditEntry.RESULT_SUCCESS);
    }

    @Test
    void detailUnknownStudentReturns404StudentNotFound() throws Exception {
        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/" + UNKNOWN_ID))
                .andExpect(status().isNotFound())
                .andReturn();
        DocumentContext json = assertErrorEnvelope(result, "STUDENT_NOT_FOUND", 404);
        assertThat((String) json.read("$.error.message")).isEqualTo("The student does not exist.");
        assertThat((List<?>) json.read("$.error.details")).isEmpty();
        assertNoStore(result);

        assertSingleAudit(AdminStudentService.ACTION_VIEW, UNKNOWN_ID, AuditEntry.RESULT_FAILURE);
    }

    @Test
    void detailNonUuidReturns400ValidationError() throws Exception {
        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/not-a-uuid"))
                .andExpect(status().isBadRequest())
                .andReturn();
        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("studentId");
        assertNoStore(result);

        assertSingleAudit(AdminStudentService.ACTION_VIEW, null, AuditEntry.RESULT_FAILURE);
    }

    @Test
    void adminAccountsAreNotVisibleThroughStudentEndpoints() throws Exception {
        Instant now = Instant.now();
        fakeStudents.seed(new AdminStudentRecord(
                ADMIN_ID, "operator@example.com", "Operator", StudentStatus.ACTIVE, UserRole.ADMIN,
                "Asia/Shanghai", "zh-CN", now, null, 0));

        mockMvc.perform(adminGet("/api/v1/admin/students/" + ADMIN_ID))
                .andExpect(status().isNotFound());
        MvcResult list = mockMvc.perform(adminGet("/api/v1/admin/students"))
                .andExpect(status().isOk()).andReturn();
        assertThat((int) assertSuccessEnvelope(list).read("$.data.page.totalElements")).isZero();
    }

    // --- practice history ---

    @Test
    void practiceHistoryReturnsRecentSubmittedAttemptsUsingTheLearnerShape() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        fakePractice.seedHistory(STUDENT_1, List.of(
                new PracticeHistoryRow(
                        UUID.fromString("aaaaaaaa-1111-4111-8111-111111111111"),
                        "写作练习一", "WRITING",
                        Instant.parse("2026-12-24T08:10:00Z"), 1, 0, 0, 90),
                new PracticeHistoryRow(
                        UUID.fromString("bbbbbbbb-2222-4222-8222-222222222222"),
                        "阅读练习一", "READING",
                        Instant.parse("2026-12-24T08:05:00Z"), 2, 2, 1, 125)));

        MvcResult result = mockMvc.perform(adminGet(
                        "/api/v1/admin/students/" + STUDENT_1 + "/practice-history"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andExpect(content().string(not(containsString(EMAIL_1))))
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((List<?>) json.read("$.data.items")).hasSize(2);
        assertThat((String) json.read("$.data.items[0].questionSetTitle")).isEqualTo("写作练习一");
        assertThat((String) json.read("$.data.items[0].skill")).isEqualTo("WRITING");
        assertThat((String) json.read("$.data.items[0].submittedAt"))
                .isEqualTo("2026-12-24T08:10:00Z");
        assertThat((Object) json.read("$.data.items[0].scorePercent")).isNull();
        assertThat((int) json.read("$.data.items[0].elapsedSeconds")).isEqualTo(90);
        assertThat((String) json.read("$.data.items[1].skill")).isEqualTo("READING");
        assertThat((int) json.read("$.data.items[1].correctCount")).isEqualTo(1);
        assertThat((int) json.read("$.data.items[1].scorePercent")).isEqualTo(50);

        assertSingleAudit(AdminStudentService.ACTION_PRACTICE_HISTORY, STUDENT_1,
                AuditEntry.RESULT_SUCCESS);
    }

    @Test
    void practiceHistoryReturnsEmptyArrayWhenStudentHasNoAttempts() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);

        MvcResult result = mockMvc.perform(adminGet(
                        "/api/v1/admin/students/" + STUDENT_1 + "/practice-history"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((List<?>) json.read("$.data.items")).isEmpty();
        assertSingleAudit(AdminStudentService.ACTION_PRACTICE_HISTORY, STUDENT_1,
                AuditEntry.RESULT_SUCCESS);
    }

    @Test
    void practiceHistoryUnknownStudentReturns404WithoutQueryingPracticeRows() throws Exception {
        MvcResult result = mockMvc.perform(adminGet(
                        "/api/v1/admin/students/" + UNKNOWN_ID + "/practice-history"))
                .andExpect(status().isNotFound())
                .andReturn();

        assertErrorEnvelope(result, "STUDENT_NOT_FOUND", 404);
        assertNoStore(result);
        assertSingleAudit(AdminStudentService.ACTION_PRACTICE_HISTORY, UNKNOWN_ID,
                AuditEntry.RESULT_FAILURE);
    }

    // --- status change ---

    @Test
    void suspendingStudentRevokesAllRefreshFamiliesAndAudits() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001"));
        seedRefreshToken(STUDENT_1, "hash-b", UUID.fromString("aaaaaaaa-0000-4000-8000-000000000002"));
        seedRefreshToken(STUDENT_2, "hash-other", UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001"));
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isEqualTo(2);

        MvcResult result = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Spamming learners\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.student.id")).isEqualTo(STUDENT_1.toString());
        assertThat((String) json.read("$.data.student.status")).isEqualTo("SUSPENDED");
        assertThat((String) json.read("$.data.student.emailMasked")).isEqualTo(MASKED_1);
        assertThat(result.getResponse().getContentAsString()).doesNotContain(EMAIL_1);

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1);
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isZero();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_2)).isEqualTo(1);

        assertSingleAudit(AdminStudentService.ACTION_STATUS, STUDENT_1, AuditEntry.RESULT_SUCCESS);
    }

    @Test
    void suspendingSelfReturns403ForbiddenAndChangesNothing() throws Exception {
        MvcResult result = mockMvc.perform(adminPatch(ADMIN_ID + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Mistake\"}"))
                .andExpect(status().isForbidden())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "FORBIDDEN", 403);
        assertThat((String) json.read("$.error.message")).isEqualTo("You do not have permission to perform this action.");
        assertNoStore(result);
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();

        assertSingleAudit(AdminStudentService.ACTION_STATUS, ADMIN_ID, AuditEntry.RESULT_FAILURE);
    }

    @Test
    void suspendingWithoutReasonReturns400AndKeepsStudentActive() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.randomUUID());

        assertValidationError(adminPatch(STUDENT_1 + "/status", "{\"status\":\"SUSPENDED\"}"), "reason");
        assertValidationError(adminPatch(STUDENT_1 + "/status",
                "{\"status\":\"SUSPENDED\",\"reason\":\"   \"}"), "reason");

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isEqualTo(1);
        assertThat(fakeAudit.entries()).hasSize(2)
                .allSatisfy(entry -> {
                    assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
                    assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_FAILURE);
                });
    }

    @Test
    void activatingStudentIgnoresReasonAndDoesNotRevokeTokens() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.SUSPENDED, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.randomUUID());

        MvcResult result = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"ACTIVE\",\"reason\":\"Appeal accepted\"}"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.student.status")).isEqualTo("ACTIVE");
        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();
        assertThat(fakeAudit.entries()).hasSize(1)
                .allSatisfy(entry -> {
                    assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
                    assertThat(entry.targetUserId()).isEqualTo(STUDENT_1);
                    assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
                });
    }

    @Test
    void statusChangeRejectsUnknownStudentsAndInvalidBodies() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);

        MvcResult missing = mockMvc.perform(adminPatch(UNKNOWN_ID + "/status",
                        "{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(missing, "STUDENT_NOT_FOUND", 404);

        MvcResult missingWithExpected = mockMvc.perform(adminPatch(UNKNOWN_ID + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Ghost account\",\"expectedStatus\":\"ACTIVE\"}"))
                .andExpect(status().isNotFound())
                .andReturn();
        assertErrorEnvelope(missingWithExpected, "STUDENT_NOT_FOUND", 404);

        assertValidationError(adminPatch(STUDENT_1 + "/status", "{\"status\":\"DISABLED\"}"), null);
        assertValidationError(adminPatch(STUDENT_1 + "/status",
                "{\"status\":\"ACTIVE\",\"expectedStatus\":\"DISABLED\"}"), null);
        assertValidationError(adminPatch(STUDENT_1 + "/status", "{\"status\":\"ACTIVE\",\"role\":\"ADMIN\"}"), null);
        assertValidationError(adminPatch(STUDENT_1 + "/status",
                "{\"status\":\"SUSPENDED\",\"reason\":\"" + "x".repeat(201) + "\"}"), null);
        assertValidationError(adminPatch("not-a-uuid/status", "{\"status\":\"ACTIVE\"}"), "studentId");

        // None of the rejected requests changed the seeded student.
        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.ACTIVE);
    }

    // --- status change concurrency guard (T13 / D19) ---

    @Test
    void matchingExpectedStatusAppliesTheTransitionAndWritesOneSuccessAudit() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.SUSPENDED, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001"));
        seedRefreshToken(STUDENT_2, "hash-b", UUID.fromString("bbbbbbbb-0000-4000-8000-000000000001"));

        MvcResult suspended = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Spamming learners\",\"expectedStatus\":\"ACTIVE\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();
        DocumentContext suspendedJson = assertSuccessEnvelope(suspended);
        assertThat((String) suspendedJson.read("$.data.student.status")).isEqualTo("SUSPENDED");
        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1);
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isZero();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_2)).isEqualTo(1);

        MvcResult activated = mockMvc.perform(adminPatch(STUDENT_2 + "/status",
                        "{\"status\":\"ACTIVE\",\"expectedStatus\":\"SUSPENDED\"}"))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext activatedJson = assertSuccessEnvelope(activated);
        assertThat((String) activatedJson.read("$.data.student.status")).isEqualTo("ACTIVE");
        assertThat(fakeStudents.require(STUDENT_2).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1);

        List<AuditEntry> entries = fakeAudit.entries();
        assertThat(entries).hasSize(2);
        assertThat(entries).extracting(AuditEntry::targetUserId).containsExactly(STUDENT_1, STUDENT_2);
        assertThat(entries).allSatisfy(entry -> {
            assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
            assertThat(entry.actorUserId()).isEqualTo(ADMIN_ID);
        });
        assertThat(entries.get(0).note()).isEqualTo("Spamming learners");
        assertThat(entries.get(1).note()).isNull();
    }

    @Test
    void concurrentSecondSuspendWithStaleExpectedStatusReturns409WithoutSecondAuditOrRevocation() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001"));

        // Administrator A saw ACTIVE and suspends first.
        mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Spamming learners\",\"expectedStatus\":\"ACTIVE\"}"))
                .andExpect(status().isOk());
        assertSingleAudit(AdminStudentService.ACTION_STATUS, STUDENT_1, AuditEntry.RESULT_SUCCESS);

        // Administrator B's stale page still carries expectedStatus=ACTIVE; nothing may change.
        MvcResult conflict = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Second admin reason\",\"expectedStatus\":\"ACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        DocumentContext json = assertErrorEnvelope(conflict, "STUDENT_STATUS_CONFLICT", 409);
        assertThat((String) json.read("$.error.message"))
                .isEqualTo("The student status has changed. Refresh and try again.");
        assertThat((List<?>) json.read("$.error.details")).isEmpty();
        assertThat(conflict.getResponse().getContentAsString()).doesNotContain(EMAIL_1).doesNotContain(EMAIL_2);

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1); // no second revocation
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isZero();

        List<AuditEntry> entries = fakeAudit.entries();
        assertThat(entries).hasSize(2);
        AuditEntry success = entries.get(0);
        assertThat(success.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
        assertThat(success.note()).isEqualTo("Spamming learners");
        AuditEntry failure = entries.get(1);
        assertThat(failure.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
        assertThat(failure.targetUserId()).isEqualTo(STUDENT_1);
        assertThat(failure.actorUserId()).isEqualTo(ADMIN_ID);
        assertThat(failure.result()).isEqualTo(AuditEntry.RESULT_FAILURE);
        assertThat(failure.note()).isNull(); // D19: a 409 never stores the suspension reason
        assertThat(String.valueOf(failure)).doesNotContain("Second admin reason").doesNotContain(EMAIL_1);
    }

    @Test
    void staleExpectedStatusOnAlreadyTargetStatusReturns409AndAddsNoSuccessAudit() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.SUSPENDED, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.randomUUID());

        // The student is already SUSPENDED, but the stale page claims it was ACTIVE.
        MvcResult conflict = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Old page reason\",\"expectedStatus\":\"ACTIVE\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();
        assertErrorEnvelope(conflict, "STUDENT_STATUS_CONFLICT", 409);

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isEqualTo(1);
        assertSingleAudit(AdminStudentService.ACTION_STATUS, STUDENT_1, AuditEntry.RESULT_FAILURE);
        assertThat(fakeAudit.entries().get(0).note()).isNull();
    }

    @Test
    void expectedStatusMismatchOnActivateReturns409WithoutChangingState() throws Exception {
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.ACTIVE, Instant.now(), null);

        MvcResult conflict = mockMvc.perform(adminPatch(STUDENT_2 + "/status",
                        "{\"status\":\"ACTIVE\",\"expectedStatus\":\"SUSPENDED\"}"))
                .andExpect(status().isConflict())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        DocumentContext json = assertErrorEnvelope(conflict, "STUDENT_STATUS_CONFLICT", 409);
        assertThat((String) json.read("$.error.message"))
                .isEqualTo("The student status has changed. Refresh and try again.");
        assertThat((List<?>) json.read("$.error.details")).isEmpty();

        assertThat(fakeStudents.require(STUDENT_2).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeAudit.entries()).hasSize(1).allSatisfy(entry -> {
            assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
            assertThat(entry.targetUserId()).isEqualTo(STUDENT_2);
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_FAILURE);
            assertThat(entry.note()).isNull();
        });
    }

    @Test
    void repeatedStatusRequestWithoutExpectedStatusIsIdempotentAndWritesNoSecondAudit() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.fromString("aaaaaaaa-0000-4000-8000-000000000001"));

        mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Abuse\"}"))
                .andExpect(status().isOk());
        assertSingleAudit(AdminStudentService.ACTION_STATUS, STUDENT_1, AuditEntry.RESULT_SUCCESS);
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1);

        MvcResult repeat = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                        "{\"status\":\"SUSPENDED\",\"reason\":\"Abuse\"}"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();
        DocumentContext json = assertSuccessEnvelope(repeat);
        assertThat((String) json.read("$.data.student.id")).isEqualTo(STUDENT_1.toString());
        assertThat((String) json.read("$.data.student.status")).isEqualTo("SUSPENDED");
        assertThat((String) json.read("$.data.student.emailMasked")).isEqualTo(MASKED_1);
        assertThat(repeat.getResponse().getContentAsString()).doesNotContain(EMAIL_1);

        // Exactly the one row from the real transition: an idempotent repeat writes no audit row.
        assertThat(fakeAudit.entries()).hasSize(1)
                .allSatisfy(entry -> {
                    assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
                    assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
                    assertThat(entry.note()).isEqualTo("Abuse");
                });
        assertThat(fakeTokens.revokeAllForUserCalls()).containsExactly(STUDENT_1); // no repeat revocation
        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.SUSPENDED);
    }

    @Test
    void repeatingTheCurrentStatusWithoutExpectedStatusIsIdempotentWithZeroAudit() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.randomUUID());

        for (int attempt = 0; attempt < 2; attempt++) {
            MvcResult result = mockMvc.perform(adminPatch(STUDENT_1 + "/status",
                            "{\"status\":\"ACTIVE\",\"reason\":\"ignored for ACTIVE\"}"))
                    .andExpect(status().isOk())
                    .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                    .andReturn();
            DocumentContext json = assertSuccessEnvelope(result);
            assertThat((String) json.read("$.data.student.status")).isEqualTo("ACTIVE");
            assertThat((String) json.read("$.data.student.emailMasked")).isEqualTo(MASKED_1);
        }

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeAudit.entries()).isEmpty();
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_1)).isEqualTo(1);
    }

    @Test
    void expectedStatusEqualToStatusIsRejectedWith400FieldErrorBeforeAnyUpdate() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.SUSPENDED, Instant.now(), null);
        seedRefreshToken(STUDENT_2, "hash-b", UUID.randomUUID());

        // Meaningless request: even though the stored status already equals the target.
        assertValidationError(adminPatch(STUDENT_1 + "/status",
                "{\"status\":\"ACTIVE\",\"expectedStatus\":\"ACTIVE\"}"), "expectedStatus");
        assertValidationError(adminPatch(STUDENT_2 + "/status",
                "{\"status\":\"SUSPENDED\",\"reason\":\"again\",\"expectedStatus\":\"SUSPENDED\"}"), "expectedStatus");

        assertThat(fakeStudents.require(STUDENT_1).status()).isEqualTo(StudentStatus.ACTIVE);
        assertThat(fakeStudents.require(STUDENT_2).status()).isEqualTo(StudentStatus.SUSPENDED);
        assertThat(fakeTokens.revokeAllForUserCalls()).isEmpty();
        assertThat(fakeTokens.liveFamilyCount(STUDENT_2)).isEqualTo(1);
        assertThat(fakeAudit.entries()).hasSize(2).allSatisfy(entry -> {
            assertThat(entry.action()).isEqualTo(AdminStudentService.ACTION_STATUS);
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_FAILURE);
        });
    }

    // --- export ---

    @Test
    void exportReturnsUtf8BomCsvWithHeaderQuotingAndFormulaGuard() throws Exception {
        Instant base = Instant.parse("2026-12-20T08:00:00Z");
        seedStudent(STUDENT_1, EMAIL_1, "=SUM(A1)", StudentStatus.ACTIVE, base, null);
        seedStudent(STUDENT_2, EMAIL_2, "Bob, \"The Boss\"", StudentStatus.ACTIVE, base.plusSeconds(60),
                base.plusSeconds(3600));
        seedStudent(STUDENT_3, EMAIL_3, "小明", StudentStatus.SUSPENDED, base.plusSeconds(120), null);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/export"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.CACHE_CONTROL, "no-store"))
                .andReturn();

        assertThat(result.getResponse().getContentType()).isEqualTo("text/csv;charset=UTF-8");
        String disposition = result.getResponse().getHeader(HttpHeaders.CONTENT_DISPOSITION);
        assertThat(disposition).matches(CSV_FILENAME);

        byte[] body = result.getResponse().getContentAsByteArray();
        assertThat(body).hasSizeGreaterThan(3);
        assertThat(new byte[]{body[0], body[1], body[2]})
                .containsExactly((byte) 0xEF, (byte) 0xBB, (byte) 0xBF);

        String csv = new String(body, StandardCharsets.UTF_8).substring(1); // drop decoded BOM
        assertThat(csv).startsWith("id,emailMasked,displayName,status,role,createdAt,lastLoginAt\r\n");
        assertThat(csv).doesNotContain(EMAIL_1).doesNotContain(EMAIL_2).doesNotContain(EMAIL_3);

        String[] lines = csv.split("\r\n");
        assertThat(lines).hasSize(4);
        // Default order is -createdAt: STUDENT_3, STUDENT_2, STUDENT_1.
        assertThat(lines[1]).startsWith(STUDENT_3 + "," + MASKED_3 + ",小明,SUSPENDED,STUDENT,2026-12-20T08:02:00Z,");
        assertThat(lines[2]).contains("\"Bob, \"\"The Boss\"\"\"");
        assertThat(lines[2]).contains(MASKED_2);
        assertThat(lines[2]).contains("2026-12-20T09:00:00Z");
        assertThat(lines[3]).startsWith(STUDENT_1 + "," + MASKED_1 + ",'=SUM(A1),ACTIVE,STUDENT,2026-12-20T08:00:00Z,");
        assertThat(lines[1]).endsWith(","); // empty lastLoginAt column

        assertSingleAudit(AdminStudentService.ACTION_EXPORT, null, AuditEntry.RESULT_SUCCESS);
    }

    @Test
    void exportExceedingMaxRowsReturns400ExportTooLargeWithoutTruncating() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_3, EMAIL_3, "Bob", StudentStatus.ACTIVE, now, null);
        adminProperties.getExport().setMaxRows(2);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/export"))
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "EXPORT_TOO_LARGE", 400);
        assertThat((String) json.read("$.error.message")).isEqualTo("The export exceeds the maximum number of rows.");
        assertThat(result.getResponse().getContentType()).startsWith(MediaType.APPLICATION_JSON_VALUE);
        assertNoStore(result);

        assertSingleAudit(AdminStudentService.ACTION_EXPORT, null, AuditEntry.RESULT_FAILURE);
    }

    @Test
    void exportUsesTheSameFiltersAsTheListEndpoint() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);
        seedStudent(STUDENT_2, EMAIL_2, "Alice", StudentStatus.SUSPENDED, now, null);

        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students/export")
                        .param("status", "SUSPENDED"))
                .andExpect(status().isOk())
                .andReturn();
        String csv = new String(result.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8).substring(1);
        String[] lines = csv.split("\r\n");
        assertThat(lines).hasSize(2);
        assertThat(lines[1]).startsWith(STUDENT_2 + "," + MASKED_2 + ",Alice,SUSPENDED,");
        assertThat(csv).doesNotContain(EMAIL_1).doesNotContain(EMAIL_2);

        MvcResult byQuery = mockMvc.perform(adminGet("/api/v1/admin/students/export").param("query", "%"))
                .andExpect(status().isOk())
                .andReturn();
        String queryCsv = new String(byQuery.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8)
                .substring(1);
        assertThat(queryCsv.split("\r\n")).hasSize(1); // header only: escaped % matches nothing

        assertValidationError(adminGet("/api/v1/admin/students/export").param("status", "DISABLED"), "status");
    }

    // --- audit & masking across every endpoint ---

    @Test
    void everyAdminCallWritesOneAuditEntryWithTheFrozenAction() throws Exception {
        Instant now = Instant.now();
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, now, null);
        seedRefreshToken(STUDENT_1, "hash-a", UUID.randomUUID());

        mockMvc.perform(adminGet("/api/v1/admin/students")).andExpect(status().isOk());
        mockMvc.perform(adminGet("/api/v1/admin/students/" + STUDENT_1)).andExpect(status().isOk());
        mockMvc.perform(adminPatch(STUDENT_1 + "/status", "{\"status\":\"SUSPENDED\",\"reason\":\"Abuse\"}"))
                .andExpect(status().isOk());
        mockMvc.perform(adminGet("/api/v1/admin/students/export")).andExpect(status().isOk());

        List<AuditEntry> entries = fakeAudit.entries();
        assertThat(entries).hasSize(4);
        assertThat(entries).extracting(AuditEntry::action).containsExactly(
                AdminStudentService.ACTION_LIST,
                AdminStudentService.ACTION_VIEW,
                AdminStudentService.ACTION_STATUS,
                AdminStudentService.ACTION_EXPORT);
        assertThat(entries).allSatisfy(entry -> {
            assertThat(entry.actorUserId()).isEqualTo(ADMIN_ID);
            assertThat(entry.actorRole()).isEqualTo("ADMIN");
            assertThat(entry.result()).isEqualTo(AuditEntry.RESULT_SUCCESS);
            assertThat(entry.ipAddress()).isEqualTo(CLIENT_IP);
            assertThat(entry.traceId()).isNotNull().isNotBlank();
            assertThat(String.valueOf(entry)).doesNotContain(EMAIL_1).doesNotContain("hash-a");
        });
        assertThat(entries).extracting(AuditEntry::targetUserId).containsExactly(
                null, STUDENT_1, STUDENT_1, null);
    }

    @Test
    void noAdminResponseEverContainsRawEmailPasswordHashOrTokens() throws Exception {
        seedStudent(STUDENT_1, EMAIL_1, "Learner", StudentStatus.ACTIVE, Instant.now(), null);
        seedRefreshToken(STUDENT_1, "hash-secret-token-hash", UUID.randomUUID());

        List<MvcResult> responses = new ArrayList<>();
        responses.add(mockMvc.perform(adminGet("/api/v1/admin/students")).andExpect(status().isOk()).andReturn());
        responses.add(mockMvc.perform(adminGet("/api/v1/admin/students/" + STUDENT_1))
                .andExpect(status().isOk()).andReturn());
        responses.add(mockMvc.perform(adminPatch(STUDENT_1 + "/status", "{\"status\":\"ACTIVE\"}"))
                .andExpect(status().isOk()).andReturn());
        responses.add(mockMvc.perform(adminGet("/api/v1/admin/students/export"))
                .andExpect(status().isOk()).andReturn());

        for (MvcResult response : responses) {
            String body = new String(response.getResponse().getContentAsByteArray(), StandardCharsets.UTF_8);
            assertThat(body)
                    .doesNotContain(EMAIL_1)
                    .doesNotContain("hash-secret-token-hash")
                    .doesNotContain("password")
                    .doesNotContain("\"token\"");
        }
        assertThat(fakeAudit.entries())
                .allSatisfy(entry -> assertThat(String.valueOf(entry))
                        .doesNotContain(EMAIL_1).doesNotContain("hash-secret-token-hash"));
    }

    // --- helpers ---

    private List<MockHttpServletRequestBuilder> adminRequests() {
        return List.of(
                get("/api/v1/admin/students"),
                get("/api/v1/admin/students/" + STUDENT_1),
                get("/api/v1/admin/students/" + STUDENT_1 + "/practice-history"),
                patch("/api/v1/admin/students/" + STUDENT_1 + "/status")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"status\":\"SUSPENDED\",\"reason\":\"test\"}"),
                get("/api/v1/admin/students/export")
        );
    }

    private MockHttpServletRequestBuilder adminGet(String path) {
        return get(path)
                .header(HttpHeaders.AUTHORIZATION, adminBearer)
                .header("X-Forwarded-For", CLIENT_IP);
    }

    private MockHttpServletRequestBuilder adminPatch(String pathSuffix, String body) {
        return patch("/api/v1/admin/students/" + pathSuffix)
                .header(HttpHeaders.AUTHORIZATION, adminBearer)
                .header("X-Forwarded-For", CLIENT_IP)
                .contentType(MediaType.APPLICATION_JSON)
                .content(body);
    }

    private String bearer(UUID userId, UserRole role) {
        return "Bearer " + accessTokenService.issue(userId, role, Instant.now());
    }

    private void seedStudent(
            UUID id,
            String email,
            String displayName,
            StudentStatus status,
            Instant createdAt,
            Instant lastLoginAt
    ) {
        seedStudent(id, email, displayName, status, createdAt, lastLoginAt, 0);
    }

    private void seedStudent(
            UUID id,
            String email,
            String displayName,
            StudentStatus status,
            Instant createdAt,
            Instant lastLoginAt,
            int activeSessionCount
    ) {
        fakeStudents.seed(new AdminStudentRecord(
                id, email, displayName, status, UserRole.STUDENT,
                "Asia/Shanghai", "zh-CN", createdAt, lastLoginAt, activeSessionCount));
    }

    private void seedRefreshToken(UUID userId, String tokenHash, UUID familyId) {
        Instant now = Instant.now().truncatedTo(ChronoUnit.MILLIS);
        fakeTokens.insert(new RefreshTokenRecord(
                UUID.randomUUID(), userId, tokenHash, familyId,
                now.plusSeconds(3600), null, null, now));
    }

    private int totalFor(String paramName, String value) throws Exception {
        MvcResult result = mockMvc.perform(adminGet("/api/v1/admin/students").param(paramName, value))
                .andExpect(status().isOk()).andReturn();
        return assertSuccessEnvelope(result).read("$.data.page.totalElements");
    }

    private List<String> idsFor(String path, String sort) throws Exception {
        MvcResult result = mockMvc.perform(adminGet(path).param("sort", sort))
                .andExpect(status().isOk()).andReturn();
        return assertSuccessEnvelope(result).read("$.data.items[*].id");
    }

    private void assertValidationError(MockHttpServletRequestBuilder request, String expectedField) throws Exception {
        MvcResult result = mockMvc.perform(request).andExpect(status().isBadRequest()).andReturn();
        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        if (expectedField != null) {
            List<Map<String, Object>> details = json.read("$.error.details");
            assertThat(details).isNotEmpty();
            assertThat(details.get(0).get("field")).isEqualTo(expectedField);
        }
        assertNoStore(result);
    }

    private void assertSingleAudit(String action, UUID target, String result) {
        List<AuditEntry> entries = fakeAudit.entries();
        assertThat(entries).hasSize(1);
        AuditEntry entry = entries.get(0);
        assertThat(entry.action()).isEqualTo(action);
        assertThat(entry.targetUserId()).isEqualTo(target);
        assertThat(entry.result()).isEqualTo(result);
        assertThat(entry.actorUserId()).isEqualTo(ADMIN_ID);
        assertThat(entry.actorRole()).isEqualTo("ADMIN");
        assertThat(entry.ipAddress()).isEqualTo(CLIENT_IP);
    }

    private static DocumentContext assertSuccessEnvelope(MvcResult result) throws Exception {
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactlyInAnyOrder("data", "meta");
        assertThat((String) json.read("$.meta.traceId")).isNotBlank();
        return json;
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

    /** Minimal practice-history double used only by the new admin endpoint tests. */
    static final class FakePracticeRepository implements PracticeRepository {

        private final ConcurrentHashMap<UUID, List<PracticeHistoryRow>> historyByUser =
                new ConcurrentHashMap<>();

        void clear() {
            historyByUser.clear();
        }

        void seedHistory(UUID userId, List<PracticeHistoryRow> rows) {
            historyByUser.put(userId, List.copyOf(rows));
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
            return List.of();
        }

        @Override
        public Optional<QuestionRow> findQuestion(UUID questionId) {
            return Optional.empty();
        }

        @Override
        public Optional<PracticeSessionRow> findSession(UUID sessionId, UUID userId) {
            return Optional.empty();
        }

        @Override
        public List<PracticeAnswerRow> findAnswers(UUID sessionId) {
            return List.of();
        }

        @Override
        public List<PracticeHistoryRow> findSubmittedHistory(UUID userId, String status, int limit) {
            if (!"SUBMITTED".equals(status)) {
                return List.of();
            }
            return historyByUser.getOrDefault(userId, List.of()).stream()
                    .sorted(Comparator.comparing(PracticeHistoryRow::submittedAt)
                            .reversed()
                            .thenComparing(row -> row.sessionId().toString(), Comparator.reverseOrder()))
                    .limit(limit)
                    .toList();
        }

        @Override
        public void createSession(PracticeSessionRow session) {
        }

        @Override
        public int submitSession(UUID sessionId, UUID userId, int correctCount, int elapsedSeconds,
                Instant submittedAt) {
            return 0;
        }

        @Override
        public void createAnswers(List<PracticeAnswerRow> answers) {
        }
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class FakeRepositoryConfiguration {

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

        @Bean
        @Primary
        InMemoryAdminStudentRepository fakeAdminStudentRepository() {
            return new InMemoryAdminStudentRepository();
        }

        @Bean
        @Primary
        FakePracticeRepository fakePracticeRepository() {
            return new FakePracticeRepository();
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
