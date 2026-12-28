package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.domain.AuditEntry;
import com.ielts.platform.business.identity.domain.RefreshTokenRecord;
import com.ielts.platform.business.identity.domain.UserAccount;
import com.ielts.platform.business.identity.security.JwtProperties;
import com.ielts.platform.business.identity.security.UserRole;
import com.ielts.platform.business.identity.service.InMemoryAuthRateLimiter;
import com.ielts.platform.business.web.TraceIdFilter;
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
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.jwt.JwtDecoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.support.AbstractPlatformTransactionManager;
import org.springframework.transaction.support.DefaultTransactionStatus;

import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

/**
 * End-to-end authentication slice tests using MockMvc + the real security filter chain,
 * BCrypt(cost 12), JWT encoder/decoder, and in-memory repository test doubles.
 */
@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(AuthApiMockMvcTest.FakeRepositoryConfiguration.class)
class AuthApiMockMvcTest {

    private static final String CLIENT_IP = "203.0.113.10";
    private static final String PASSWORD = "Ielts2026!";
    private static final String EMAIL = "learner@example.com";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private JwtDecoder jwtDecoder;

    @Autowired
    private InMemoryAuthRateLimiter rateLimiter;

    @Autowired
    private InMemoryIdentityRepositories.FakeIdentityUserRepository fakeUsers;

    @Autowired
    private InMemoryIdentityRepositories.FakeRefreshTokenRepository fakeTokens;

    @Autowired
    private InMemoryIdentityRepositories.FakeAuditLogRepository fakeAudit;

    @BeforeEach
    void resetState() {
        rateLimiter.reset();
        fakeUsers.clear();
        fakeTokens.clear();
        fakeAudit.clear();
    }

    // --- register ---

    @Test
    void registerReturns201WithStudentRoleAndContractClaims() throws Exception {
        MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                .andExpect(status().isCreated())
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.user.id")).isNotBlank();
        assertThat((String) json.read("$.data.user.email")).isEqualTo(EMAIL);
        assertThat((String) json.read("$.data.user.displayName")).isEqualTo("小明");
        assertThat((String) json.read("$.data.user.status")).isEqualTo("ACTIVE");
        assertThat((String) json.read("$.data.user.role")).isEqualTo("STUDENT");
        assertThat((String) json.read("$.data.user.createdAt")).matches("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$");
        assertThat((int) json.read("$.data.accessTokenExpiresIn")).isEqualTo(900);
        assertThat((String) json.read("$.data.refreshToken")).matches("^[A-Za-z0-9_-]{43}$");
        assertThat((String) json.read("$.data.refreshTokenExpiresAt"))
                .matches("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), PASSWORD);

        String accessToken = json.read("$.data.accessToken");
        String refreshToken = json.read("$.data.refreshToken");
        Jwt jwt = jwtDecoder.decode(accessToken);
        assertThat(jwt.getSubject()).isEqualTo(json.read("$.data.user.id"));
        assertThat(jwt.getClaimAsString("role")).isEqualTo("STUDENT");
        assertThat(jwt.getClaimAsString("jti")).isNotBlank();
        assertThat(jwt.getClaimAsString("iss")).isEqualTo(jwtProperties.getIssuer());
        assertThat(jwt.getAudience()).containsExactly(jwtProperties.getAudience());
        assertThat(jwt.getExpiresAt()).isNotNull();
        assertThat(jwt.getIssuedAt()).isNotNull();
        assertThat(jwt.getExpiresAt().getEpochSecond() - jwt.getIssuedAt().getEpochSecond()).isEqualTo(900);
        assertThat(jwt.getClaims()).doesNotContainKey("tid");

        UserAccount stored = fakeUsers.requireByEmail(EMAIL);
        assertThat(stored.passwordHash()).matches("^\\$2[aby]\\$12\\$.{53}$");
        assertThat(stored.passwordHash()).doesNotContain(PASSWORD);
        assertThat(fakeTokens.findByTokenHash(sha256Hex(refreshToken))).isPresent();
        assertThat(fakeTokens.findByTokenHash(refreshToken)).isEmpty();
    }

    @Test
    void registerDuplicateEmailReturns409EmailAlreadyExists() throws Exception {
        performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                .andExpect(status().isCreated());
        MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                .andExpect(status().isConflict())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "EMAIL_ALREADY_EXISTS", 409);
        assertThat((String) json.read("$.error.message")).isEqualTo("This email is already registered.");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), PASSWORD);
    }

    @Test
    void registerPasswordShorterThan8BytesReturns400() throws Exception {
        MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, "Abcdefg"), CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("password");
        assertThat((String) json.read("$.error.details[0].reason")).isEqualTo("密码需为 8–20 位，你当前输入了 7 位");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), "Abcdefg");
    }

    @Test
    void registerPasswordLongerThan20CharsReturns400WithExactLength() throws Exception {
        String longPassword = "Aa1!".repeat(6);
        MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, longPassword), CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        assertThat((String) json.read("$.error.details[0].field")).isEqualTo("password");
        assertThat((String) json.read("$.error.details[0].reason")).isEqualTo("密码需为 8–20 位，你当前输入了 24 位");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), longPassword);
    }

    @Test
    void registerWeakPasswordNamesTheMissingCharacterClasses() throws Exception {
        MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, "ielts2026"), CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();

        DocumentContext json = assertErrorEnvelope(result, "WEAK_PASSWORD", 400);
        String message = json.read("$.error.message");
        assertThat(message).contains("密码还缺少：大写字母、英文符号");
        assertThat(message).contains("8–20 位");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), "ielts2026");
    }

    @Test
    void registerRequestContainingRoleIsRejectedWith400() throws Exception {
        String body = "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD
                + "\",\"displayName\":\"小明\",\"role\":\"ADMIN\"}";
        MvcResult result = performPost("/api/v1/auth/register", body, CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();

        assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        assertNoStore(result);
        assertThat(fakeUsers.findByEmail(EMAIL)).isEmpty();
    }

    @Test
    void registerWithUnknownPropertyAndInvalidTimezoneReturns400() throws Exception {
        String unknown = "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD
                + "\",\"displayName\":\"小明\",\"surprise\":1}";
        MvcResult unknownResult = performPost("/api/v1/auth/register", unknown, CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();
        assertErrorEnvelope(unknownResult, "VALIDATION_ERROR", 400);

        String badZone = "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD
                + "\",\"displayName\":\"小明\",\"timezone\":\"Mars/Olympus\"}";
        MvcResult zoneResult = performPost("/api/v1/auth/register", badZone, CLIENT_IP)
                .andExpect(status().isBadRequest())
                .andReturn();
        assertErrorEnvelope(zoneResult, "VALIDATION_ERROR", 400);
    }

    // --- login ---

    @Test
    void loginSucceedsAndIssuesFreshTokenPair() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());

        MvcResult result = performPost("/api/v1/auth/login",
                "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}", CLIENT_IP)
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.user.id")).isEqualTo(registered.read("$.data.user.id"));
        assertThat((String) json.read("$.data.user.role")).isEqualTo("STUDENT");
        assertThat((int) json.read("$.data.accessTokenExpiresIn")).isEqualTo(900);
        assertThat((String) json.read("$.data.refreshToken"))
                .isNotEqualTo(registered.read("$.data.refreshToken"));
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), PASSWORD);
    }

    @Test
    void loginRecordsLastLoginAtOnlyOnSuccessfulLogin() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        UUID userId = UUID.fromString(registered.read("$.data.user.id"));
        assertThat(fakeUsers.lastLoginAtOf(userId)).as("register must not set last_login_at").isNull();

        performPost("/api/v1/auth/login",
                "{\"email\":\"" + EMAIL + "\",\"password\":\"WrongPass123!\"}", CLIENT_IP)
                .andExpect(status().isUnauthorized());
        assertThat(fakeUsers.lastLoginAtOf(userId)).as("failed login must not set last_login_at").isNull();

        Instant beforeLogin = Instant.now().minusSeconds(1);
        performPost("/api/v1/auth/login",
                "{\"email\":\"" + EMAIL + "\",\"password\":\"" + PASSWORD + "\"}", CLIENT_IP)
                .andExpect(status().isOk());
        Instant recorded = fakeUsers.lastLoginAtOf(userId);
        assertThat(recorded).isNotNull().isAfterOrEqualTo(beforeLogin).isBeforeOrEqualTo(Instant.now());
    }

    @Test
    void loginUnknownEmailAndWrongPasswordReturnIdenticalError() throws Exception {
        performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                .andExpect(status().isCreated());

        MvcResult wrongPassword = performPost("/api/v1/auth/login",
                "{\"email\":\"" + EMAIL + "\",\"password\":\"WrongPass123!\"}", CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        MvcResult unknownEmail = performPost("/api/v1/auth/login",
                "{\"email\":\"nobody@example.com\",\"password\":\"WrongPass123!\"}", CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();

        for (MvcResult result : List.of(wrongPassword, unknownEmail)) {
            DocumentContext json = assertErrorEnvelope(result, "INVALID_CREDENTIALS", 401);
            assertThat((String) json.read("$.error.message")).isEqualTo("Invalid email or password.");
            assertNoStore(result);
        }
        assertThat((String) JsonPath.parse(wrongPassword.getResponse().getContentAsString()).read("$.error.code"))
                .isEqualTo(JsonPath.parse(unknownEmail.getResponse().getContentAsString()).read("$.error.code"));
        assertThat((String) JsonPath.parse(wrongPassword.getResponse().getContentAsString()).read("$.error.message"))
                .isEqualTo(JsonPath.parse(unknownEmail.getResponse().getContentAsString()).read("$.error.message"));
        assertNoSecrets(wrongPassword.getResponse().getContentAsString() + unknownEmail.getResponse().getContentAsString(),
                "WrongPass123!");
    }

    @Test
    void loginPasswordLongerThan72BytesReturns400() throws Exception {
        String longPassword = "b".repeat(73);
        MvcResult result = performPost("/api/v1/auth/login",
                "{\"email\":\"" + EMAIL + "\",\"password\":\"" + longPassword + "\"}", CLIENT_IP)
                .andExpect(status().isBadRequest()).andReturn();
        assertErrorEnvelope(result, "VALIDATION_ERROR", 400);
        assertNoSecrets(result.getResponse().getContentAsString(), longPassword);
    }

    // --- refresh ---

    @Test
    void refreshRotatesTokenAndReuseRevokesWholeFamily() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String firstRefresh = registered.read("$.data.refreshToken");
        RefreshTokenRecord firstRecord = fakeTokens.findByTokenHash(sha256Hex(firstRefresh)).orElseThrow();

        MvcResult rotatedResult = performPost("/api/v1/auth/refresh", refreshBody(firstRefresh), CLIENT_IP)
                .andExpect(status().isOk()).andReturn();
        DocumentContext rotated = assertSuccessEnvelope(rotatedResult);
        String secondRefresh = rotated.read("$.data.refreshToken");
        assertThat(secondRefresh).isNotEqualTo(firstRefresh);
        assertThat((int) rotated.read("$.data.accessTokenExpiresIn")).isEqualTo(900);
        RefreshTokenRecord secondRecord = fakeTokens.findByTokenHash(sha256Hex(secondRefresh)).orElseThrow();
        assertThat(secondRecord.familyId()).isEqualTo(firstRecord.familyId());
        assertThat(secondRecord.revokedAt()).isNull();
        assertThat(fakeTokens.findByTokenHash(sha256Hex(firstRefresh)).orElseThrow().revokedAt()).isNotNull();
        assertThat(fakeTokens.findByTokenHash(sha256Hex(firstRefresh)).orElseThrow().replacedBy())
                .isEqualTo(secondRecord.id());
        assertNoStore(rotatedResult);

        MvcResult reuseResult = performPost("/api/v1/auth/refresh", refreshBody(firstRefresh), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        DocumentContext reuse = assertErrorEnvelope(reuseResult, "TOKEN_REVOKED", 401);
        assertThat((String) reuse.read("$.error.message")).isEqualTo("The refresh token has been revoked.");
        assertNoStore(reuseResult);

        MvcResult familyVictim = performPost("/api/v1/auth/refresh", refreshBody(secondRefresh), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(familyVictim, "TOKEN_REVOKED", 401);
        assertThat(fakeTokens.byFamily(firstRecord.familyId()))
                .allSatisfy(token -> assertThat(token.revokedAt()).isNotNull());
    }

    @Test
    void refreshExpiredTokenReturns401TokenExpired() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String refreshToken = registered.read("$.data.refreshToken");
        fakeTokens.expireToken(sha256Hex(refreshToken), Instant.now().minusSeconds(5));

        MvcResult result = performPost("/api/v1/auth/refresh", refreshBody(refreshToken), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        DocumentContext json = assertErrorEnvelope(result, "TOKEN_EXPIRED", 401);
        assertThat((String) json.read("$.error.message")).isEqualTo("The refresh token has expired.");
        assertNoStore(result);
        assertNoSecrets(result.getResponse().getContentAsString(), refreshToken);
    }

    @Test
    void refreshUnknownTokenReturns401TokenRevokedAndBadBodyReturns400() throws Exception {
        MvcResult unknown = performPost("/api/v1/auth/refresh", refreshBody("A".repeat(43)), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(unknown, "TOKEN_REVOKED", 401);

        MvcResult badBody = performPost("/api/v1/auth/refresh", "{\"refreshToken\":\"bad token!\"}", CLIENT_IP)
                .andExpect(status().isBadRequest()).andReturn();
        assertErrorEnvelope(badBody, "VALIDATION_ERROR", 400);
    }

    // --- logout ---

    @Test
    void logoutRevokesFamilyAndReturns204() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String accessToken = registered.read("$.data.accessToken");
        String refreshToken = registered.read("$.data.refreshToken");
        RefreshTokenRecord record = fakeTokens.findByTokenHash(sha256Hex(refreshToken)).orElseThrow();

        MvcResult result = performPost("/api/v1/auth/logout", refreshBody(refreshToken), CLIENT_IP,
                "Bearer " + accessToken)
                .andExpect(status().isNoContent())
                .andReturn();
        assertThat(result.getResponse().getContentAsString()).isEmpty();
        assertThat(result.getResponse().getHeader("X-Trace-Id")).isNotBlank();
        assertNoStore(result);
        assertThat(fakeTokens.byFamily(record.familyId()))
                .allSatisfy(token -> assertThat(token.revokedAt()).isNotNull());

        MvcResult afterLogout = performPost("/api/v1/auth/refresh", refreshBody(refreshToken), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(afterLogout, "TOKEN_REVOKED", 401);
    }

    @Test
    void logoutWithAnotherUsersRefreshTokenReturns401AndDoesNotRevokeIt() throws Exception {
        DocumentContext userA = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody("a@example.com", PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        DocumentContext userB = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody("b@example.com", PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());

        MvcResult result = performPost("/api/v1/auth/logout", refreshBody(userB.read("$.data.refreshToken")), CLIENT_IP,
                "Bearer " + userA.read("$.data.accessToken"))
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(result, "UNAUTHORIZED", 401);
        assertNoStore(result);
        assertThat(fakeTokens.findByTokenHash(sha256Hex(userB.read("$.data.refreshToken"))).orElseThrow().revokedAt())
                .isNull();
    }

    @Test
    void repeatedLogoutBySameUserIsIdempotent() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String bearer = "Bearer " + registered.read("$.data.accessToken");
        String body = refreshBody(registered.read("$.data.refreshToken"));

        performPost("/api/v1/auth/logout", body, CLIENT_IP, bearer)
                .andExpect(status().isNoContent());
        MvcResult repeated = performPost("/api/v1/auth/logout", body, CLIENT_IP, bearer)
                .andExpect(status().isNoContent())
                .andReturn();
        assertNoStore(repeated);
    }

    @Test
    void logoutWithoutBearerReturns401Unauthorized() throws Exception {
        MvcResult result = performPost("/api/v1/auth/logout", refreshBody("A".repeat(43)), CLIENT_IP)
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(result, "UNAUTHORIZED", 401);
        assertNoStore(result);
    }

    // --- me ---

    @Test
    void meWithoutTokenReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/me").header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isUnauthorized()).andReturn();
        assertErrorEnvelope(result, "UNAUTHORIZED", 401);
        assertNoStore(result);
    }

    @Test
    void meReadsRoleFromDatabaseRatherThanJwtClaim() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String userId = registered.read("$.data.user.id");
        String accessToken = registered.read("$.data.accessToken");
        assertThat(jwtDecoder.decode(accessToken).getClaimAsString("role")).isEqualTo("STUDENT");

        fakeUsers.updateRole(java.util.UUID.fromString(userId), UserRole.ADMIN);

        MvcResult result = mockMvc.perform(get("/api/v1/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + accessToken)
                        .header("X-Forwarded-For", CLIENT_IP))
                .andExpect(status().isOk())
                .andReturn();
        DocumentContext json = assertSuccessEnvelope(result);
        assertThat((String) json.read("$.data.user.id")).isEqualTo(userId);
        assertThat((String) json.read("$.data.user.email")).isEqualTo(EMAIL);
        assertThat((String) json.read("$.data.user.displayName")).isEqualTo("小明");
        assertThat((String) json.read("$.data.user.status")).isEqualTo("ACTIVE");
        assertThat((String) json.read("$.data.user.role")).isEqualTo("ADMIN");
        assertThat((String) json.read("$.data.user.timezone")).isEqualTo("Asia/Shanghai");
        assertThat((String) json.read("$.data.user.locale")).isEqualTo("zh-CN");
        assertThat((String) json.read("$.data.user.createdAt"))
                .matches("^\\d{4}-\\d{2}-\\d{2}T\\d{2}:\\d{2}:\\d{2}\\.\\d{3}Z$");
        assertNoStore(result);
    }

    // --- rate limiting ---

    @Test
    void exceedingIpRateLimitReturns429WithRetryAfter() throws Exception {
        String ip = "203.0.113.50";
        for (int i = 0; i < 20; i++) {
            performPost("/api/v1/auth/refresh", refreshBody("A".repeat(43) + i % 10), ip)
                    .andExpect(status().isUnauthorized());
        }
        MvcResult limited = performPost("/api/v1/auth/refresh", refreshBody("A".repeat(43)), ip)
                .andExpect(status().isTooManyRequests())
                .andReturn();

        assertErrorEnvelope(limited, "RATE_LIMITED", 429);
        DocumentContext json = JsonPath.parse(limited.getResponse().getContentAsString());
        assertThat((String) json.read("$.error.message")).isEqualTo("Too many requests. Please try again later.");
        assertThat(Integer.parseInt(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isGreaterThanOrEqualTo(1);
        assertNoStore(limited);
    }

    @Test
    void failedLoginCounterIndependentlyTriggers429WithRetryAfter() throws Exception {
        for (int i = 0; i < 5; i++) {
            performPost("/api/v1/auth/login",
                    "{\"email\":\"target@example.com\",\"password\":\"WrongPass123!\"}",
                    "198.51.100." + (10 + i))
                    .andExpect(status().isUnauthorized());
        }
        MvcResult limited = performPost("/api/v1/auth/login",
                "{\"email\":\"target@example.com\",\"password\":\"WrongPass123!\"}", "198.51.100.99")
                .andExpect(status().isTooManyRequests())
                .andReturn();

        assertErrorEnvelope(limited, "RATE_LIMITED", 429);
        assertThat(Integer.parseInt(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isGreaterThanOrEqualTo(1);
        assertNoStore(limited);
    }

    @Test
    void exceedingAccountRateLimitReturns429WithRetryAfter() throws Exception {
        MvcResult limited = null;
        // BCrypt(cost 12) takes ~250ms per attempt, so the token bucket refills during the loop.
        for (int i = 0; i < 30 && limited == null; i++) {
            MvcResult result = performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD),
                    "192.0.2." + (10 + i)).andReturn();
            assertThat(result.getResponse().getStatus()).isIn(201, 409, 429);
            if (result.getResponse().getStatus() == 429) {
                limited = result;
            }
        }
        assertThat(limited).as("Account dimension eventually returns 429").isNotNull();

        assertErrorEnvelope(limited, "RATE_LIMITED", 429);
        assertThat(Integer.parseInt(limited.getResponse().getHeader(HttpHeaders.RETRY_AFTER))).isGreaterThanOrEqualTo(1);
        assertNoStore(limited);
    }

    @Test
    void errorResponsesNeverContainPasswordsHashesTokensOrSecret() throws Exception {
        DocumentContext registered = assertSuccessEnvelope(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isCreated()).andReturn());
        String refreshToken = registered.read("$.data.refreshToken");
        String passwordHash = fakeUsers.requireByEmail(EMAIL).passwordHash();

        List<MvcResult> failures = List.of(
                performPost("/api/v1/auth/register", registerBody(EMAIL, PASSWORD), CLIENT_IP)
                        .andExpect(status().isConflict()).andReturn(),
                performPost("/api/v1/auth/login",
                        "{\"email\":\"" + EMAIL + "\",\"password\":\"BadPass123!\"}", CLIENT_IP)
                        .andExpect(status().isUnauthorized()).andReturn(),
                performPost("/api/v1/auth/refresh", refreshBody("A".repeat(43)), CLIENT_IP)
                        .andExpect(status().isUnauthorized()).andReturn()
        );
        for (MvcResult failure : failures) {
            assertErrorEnvelope(failure, null, failure.getResponse().getStatus());
            assertNoSecrets(failure.getResponse().getContentAsString(),
                    PASSWORD, passwordHash, refreshToken, sha256Hex(refreshToken), jwtProperties.getSecret());
        }
    }

    // --- T100: trusted proxy / client ip resolution ---

    @Test
    void spoofedForwardedForFromUntrustedPeerCannotForgeAuditIp() throws Exception {
        MvcResult result = performPostFrom(
                "/api/v1/auth/register", registerBody(EMAIL, PASSWORD), "198.51.100.9", "1.2.3.4")
                .andExpect(status().isCreated())
                .andReturn();
        assertSuccessEnvelope(result);

        assertThat(lastAuditIp()).isEqualTo("198.51.100.9");
    }

    @Test
    void trustedProxyChainRecordsRightmostUntrustedHopAsAuditIp() throws Exception {
        MvcResult result = performPostFrom(
                "/api/v1/auth/register", registerBody(EMAIL, PASSWORD), "127.0.0.1", "1.2.3.4, 203.0.113.55")
                .andExpect(status().isCreated())
                .andReturn();
        assertSuccessEnvelope(result);

        assertThat(lastAuditIp()).isEqualTo("203.0.113.55");
    }

    @Test
    void loginRateLimitCountsResolvedIpSoRotatingSpoofedHeaderDoesNotResetIt() throws Exception {
        for (int i = 0; i < 10; i++) {
            performPostFrom("/api/v1/auth/login",
                    "{\"email\":\"nobody" + i + "@example.com\",\"password\":\"WrongPass123!\"}",
                    "198.51.100.9", "10.0.0." + (i + 1))
                    .andExpect(status().isUnauthorized());
        }
        MvcResult limited = performPostFrom("/api/v1/auth/login",
                "{\"email\":\"nobody99@example.com\",\"password\":\"WrongPass123!\"}",
                "198.51.100.9", "10.0.0.99")
                .andExpect(status().isTooManyRequests())
                .andReturn();
        assertErrorEnvelope(limited, "RATE_LIMITED", 429);
    }

    // --- helpers ---

    private org.springframework.test.web.servlet.ResultActions performPost(String path, String body, String ip)
            throws Exception {
        return performPost(path, body, ip, null);
    }

    private org.springframework.test.web.servlet.ResultActions performPost(
            String path, String body, String ip, String authorization
    ) throws Exception {
        return performPostFrom(path, body, "127.0.0.1", ip, authorization);
    }

    private org.springframework.test.web.servlet.ResultActions performPostFrom(
            String path, String body, String remoteAddr, String forwardedFor
    ) throws Exception {
        return performPostFrom(path, body, remoteAddr, forwardedFor, null);
    }

    private org.springframework.test.web.servlet.ResultActions performPostFrom(
            String path, String body, String remoteAddr, String forwardedFor, String authorization
    ) throws Exception {
        var builder = post(path)
                .contentType(MediaType.APPLICATION_JSON)
                .header("X-Forwarded-For", forwardedFor)
                .with(request -> {
                    request.setRemoteAddr(remoteAddr);
                    return request;
                })
                .content(body);
        if (authorization != null) {
            builder.header(HttpHeaders.AUTHORIZATION, authorization);
        }
        return mockMvc.perform(builder);
    }

    private String lastAuditIp() {
        List<AuditEntry> entries = fakeAudit.entries();
        assertThat(entries).isNotEmpty();
        return entries.get(entries.size() - 1).ipAddress();
    }

    private static String registerBody(String email, String password) {
        return "{\"email\":\"" + email + "\",\"password\":\"" + password + "\",\"displayName\":\"小明\"}";
    }

    private static String refreshBody(String refreshToken) {
        return "{\"refreshToken\":\"" + refreshToken + "\"}";
    }

    private static DocumentContext assertSuccessEnvelope(MvcResult result) throws Exception {
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactlyInAnyOrder("data", "meta");
        assertThat((String) json.read("$.meta.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        assertThat(result.getResponse().getHeader(TraceIdFilter.HEADER_NAME)).isNotBlank();
        return json;
    }

    private static DocumentContext assertErrorEnvelope(MvcResult result, String expectedCode, int expectedStatus)
            throws Exception {
        assertThat(result.getResponse().getStatus()).isEqualTo(expectedStatus);
        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        if (expectedCode != null) {
            assertThat((String) json.read("$.error.code")).isEqualTo(expectedCode);
        }
        assertThat((String) json.read("$.error.message")).isNotBlank();
        assertThat((String) json.read("$.error.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        return json;
    }

    private static void assertNoStore(MvcResult result) {
        assertThat(result.getResponse().getHeader(HttpHeaders.CACHE_CONTROL)).isEqualTo("no-store");
    }

    private static void assertNoSecrets(String body, String... secrets) {
        for (String secret : secrets) {
            assertThat(body).doesNotContain(secret);
        }
    }

    private static String sha256Hex(String value) {
        try {
            return HexFormat.of().formatHex(
                    MessageDigest.getInstance("SHA-256").digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (Exception ex) {
            throw new IllegalStateException(ex);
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
