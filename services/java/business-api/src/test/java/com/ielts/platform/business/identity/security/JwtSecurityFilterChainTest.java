package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.web.ApiResponse;
import com.ielts.platform.business.web.TraceIdFilter;
import com.jayway.jsonpath.DocumentContext;
import com.jayway.jsonpath.JsonPath;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.test.context.TestConfiguration;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Import;
import org.springframework.http.HttpHeaders;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.GrantedAuthority;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.crypto.password.PasswordEncoder;
import org.springframework.security.oauth2.jose.jws.MacAlgorithm;
import org.springframework.security.oauth2.jwt.JwsHeader;
import org.springframework.security.oauth2.jwt.JwtClaimsSet;
import org.springframework.security.oauth2.jwt.JwtEncoder;
import org.springframework.security.oauth2.jwt.JwtEncoderParameters;
import org.springframework.security.oauth2.jwt.NimbusJwtEncoder;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.SecretKey;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.options;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

@SpringBootTest(properties = {
        "spring.datasource.password=test-only-password",
        "spring.data.redis.password=test-only-password",
        "app.redis.monitor.enabled=false",
        "spring.config.import=optional:configtree:/run/secrets/"
})
@AutoConfigureMockMvc
@Import(JwtSecurityFilterChainTest.SecurityProbeConfiguration.class)
class JwtSecurityFilterChainTest {

    private static final UUID USER_ID = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
    // Probe path under /api/v1/admin/** distinct from the real /api/v1/admin/students controller.
    private static final String ADMIN_STUDENTS_PATH = "/api/v1/admin/probe/students";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JwtProperties jwtProperties;

    @Autowired
    private PasswordEncoder passwordEncoder;

    @Autowired
    private ApiAccessDeniedHandler accessDeniedHandler;

    @Test
    void missingTokenReturns401UnauthorizedEnvelopeWithoutHtml() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
        String body = result.getResponse().getContentAsString();
        assertThat(body).doesNotContain("<html", "<HTML", "<!DOCTYPE");
        assertThat(result.getResponse().getContentType()).contains("application/json");
        assertThat(result.getResponse().getHeader(HttpHeaders.WWW_AUTHENTICATE)).isEqualTo("Bearer");
    }

    @Test
    void expiredTokenReturns401TokenExpired() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().minusSeconds(600),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "TOKEN_EXPIRED");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("<html", "<HTML");
    }

    @Test
    void validTokenAuthenticatesAndCurrentUserResolvesClaims() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        assertThat((String) json.read("$.data.userId")).isEqualTo(USER_ID.toString());
        assertThat((String) json.read("$.data.principalName")).isEqualTo(USER_ID.toString());
        assertThat((List<String>) json.read("$.data.authorities"))
                .containsExactly(RoleAuthority.of(UserRole.STUDENT));
        assertThat((String) json.read("$.meta.traceId"))
                .isNotBlank()
                .isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
    }

    @Test
    void tokenSignedWithWrongKeyReturns401Unauthorized() throws Exception {
        String otherSecret = "another-hs256-secret-used-only-for-negative-tests-0123456789";
        String token = signToken(
                otherSecret,
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void tokenWithWrongIssuerReturns401Unauthorized() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                "some-other-issuer",
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void tokenWithWrongAudienceReturns401Unauthorized() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                "some-other-audience",
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void tokenWithoutExpiryClaimReturns401Unauthorized() throws Exception {
        SecretKey key = new SecretKeySpec(
                jwtProperties.getSecret().getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key).build();
        JwtClaimsSet claims = JwtClaimsSet.builder()
                .issuer(jwtProperties.getIssuer())
                .subject(USER_ID.toString())
                .audience(List.of(jwtProperties.getAudience()))
                .issuedAt(Instant.now())
                .build();
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        String token = encoder.encode(JwtEncoderParameters.from(header, claims)).getTokenValue();

        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void malformedBearerTokenReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer not-a-jwt"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void logoutWithoutTokenReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout"))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
        assertThat(result.getResponse().getContentAsString()).doesNotContain("<html", "<HTML");
    }

    @Test
    void logoutWithValidTokenPassesSecurityAndReachesRouting() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(post("/api/v1/auth/logout")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isBadRequest())
                .andReturn();

        // T07 added the endpoint: authentication succeeds and the missing request body is rejected
        // by request validation rather than by the security filter chain.
        assertErrorEnvelope(result, "VALIDATION_ERROR");
    }

    @Test
    void healthEndpointRemainsPublicAndStructurallyUnchanged() throws Exception {
        MvcResult result = mockMvc.perform(get("/api/v1/health"))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactlyInAnyOrder("data", "meta");
        assertThat((String) json.read("$.data.status")).isEqualTo("UP");
        assertThat((String) json.read("$.data.service")).isEqualTo("business-api");
    }

    @Test
    void actuatorHealthRemainsPublic() throws Exception {
        MvcResult liveness = mockMvc.perform(get("/actuator/health/liveness"))
                .andExpect(status().isOk())
                .andReturn();
        assertThat(liveness.getResponse().getContentAsString()).contains("UP");

        // Readiness needs MySQL, which is not running under unit tests; 503 is still a security pass,
        // only 401/403 would mean the allow-list regressed.
        MvcResult health = mockMvc.perform(get("/actuator/health")).andReturn();
        assertThat(health.getResponse().getStatus()).isIn(200, 503);
    }

    @Test
    void otherEndpointsRequireAuthentication() throws Exception {
        mockMvc.perform(get("/api/v1/me"))
                .andExpect(status().isUnauthorized());
        mockMvc.perform(get("/actuator/prometheus"))
                .andExpect(status().isUnauthorized());
    }

    @Test
    void developmentCorsPreflightAllowsLocalhostFrontend() throws Exception {
        mockMvc.perform(options("/api/v1/health")
                        .header(HttpHeaders.ORIGIN, "http://localhost:5173")
                        .header(HttpHeaders.ACCESS_CONTROL_REQUEST_METHOD, "GET"))
                .andExpect(status().isOk())
                .andExpect(header().string(HttpHeaders.ACCESS_CONTROL_ALLOW_ORIGIN, "http://localhost:5173"));
    }

    @Test
    void accessDeniedHandlerWritesForbiddenEnvelope() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest();
        String traceId = "0123456789abcdef0123456789abcdef";
        request.setAttribute(TraceIdFilter.class.getName() + ".traceId", traceId);
        MockHttpServletResponse response = new MockHttpServletResponse();

        accessDeniedHandler.handle(request, response, new AccessDeniedException("denied"));

        assertThat(response.getStatus()).isEqualTo(403);
        DocumentContext json = JsonPath.parse(response.getContentAsString());
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        assertThat((String) json.read("$.error.code")).isEqualTo("FORBIDDEN");
        assertThat((String) json.read("$.error.message")).isNotBlank();
        assertThat((String) json.read("$.error.traceId")).isEqualTo(traceId);
    }

    @Test
    void passwordEncoderIsBcryptWithCost12() {
        assertThat(passwordEncoder).isInstanceOf(BCryptPasswordEncoder.class);
        String hash = passwordEncoder.encode("correct horse battery staple");
        assertThat(hash).matches("^\\$2[aby]\\$12\\$.{53}$");
        assertThat(passwordEncoder.matches("correct horse battery staple", hash)).isTrue();
    }

    // --- R5.1: role-based authorization ---

    @Test
    void studentAccessToAdminEndpointReturns403ForbiddenEnvelope() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT);

        MvcResult result = mockMvc.perform(get(ADMIN_STUDENTS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andReturn();

        assertErrorEnvelope(result, "FORBIDDEN");
    }

    @Test
    void missingTokenToAdminEndpointReturns401Unauthorized() throws Exception {
        MvcResult result = mockMvc.perform(get(ADMIN_STUDENTS_PATH))
                .andExpect(status().isUnauthorized())
                .andReturn();

        assertErrorEnvelope(result, "UNAUTHORIZED");
    }

    @Test
    void adminAccessToAdminEndpointPassesSecurityChain() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.ADMIN);

        MvcResult result = mockMvc.perform(get(ADMIN_STUDENTS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();

        DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
        assertThat((String) json.read("$.data.userId")).isEqualTo(USER_ID.toString());
        assertThat((String) json.read("$.data.role")).isEqualTo(UserRole.ADMIN.name());
    }

    @Test
    void tokenWithoutRoleClaimGrantsNoAuthorityAndIsForbiddenOnAdminEndpoint() throws Exception {
        String token = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                null);

        MvcResult authoritiesResult = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((List<String>) JsonPath.parse(authoritiesResult.getResponse().getContentAsString())
                .read("$.data.authorities")).isEmpty();

        MvcResult result = mockMvc.perform(get(ADMIN_STUDENTS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andReturn();
        assertErrorEnvelope(result, "FORBIDDEN");
    }

    @Test
    void tokenWithInvalidRoleClaimGrantsNoAuthorityAndIsForbiddenOnAdminEndpoint() throws Exception {
        String token = signTokenWithRoleValue(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                "SUPERUSER");

        MvcResult authoritiesResult = mockMvc.perform(get("/api/v1/probe/secure/me")
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isOk())
                .andReturn();
        assertThat((List<String>) JsonPath.parse(authoritiesResult.getResponse().getContentAsString())
                .read("$.data.authorities")).isEmpty();

        MvcResult result = mockMvc.perform(get(ADMIN_STUDENTS_PATH)
                        .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                .andExpect(status().isForbidden())
                .andReturn();
        assertErrorEnvelope(result, "FORBIDDEN");
    }

    @Test
    void legacyClaimPresenceDoesNotAffectAuthentication() throws Exception {
        String withoutLegacyClaim = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT,
                false);
        String withLegacyClaim = signToken(
                jwtProperties.getSecret(),
                jwtProperties.getIssuer(),
                jwtProperties.getAudience(),
                Instant.now().plusSeconds(300),
                UserRole.STUDENT,
                true);

        for (String token : List.of(withoutLegacyClaim, withLegacyClaim)) {
            MvcResult result = mockMvc.perform(get("/api/v1/probe/secure/me")
                            .header(HttpHeaders.AUTHORIZATION, "Bearer " + token))
                    .andExpect(status().isOk())
                    .andReturn();
            DocumentContext json = JsonPath.parse(result.getResponse().getContentAsString());
            assertThat((String) json.read("$.data.userId")).isEqualTo(USER_ID.toString());
            assertThat((List<String>) json.read("$.data.authorities"))
                    .containsExactly(RoleAuthority.of(UserRole.STUDENT));
        }
    }

    private String signToken(
            String secret,
            String issuer,
            String audience,
            Instant expiresAt,
            UserRole role
    ) {
        return signToken(secret, issuer, audience, expiresAt, role, false);
    }

    private String signToken(
            String secret,
            String issuer,
            String audience,
            Instant expiresAt,
            UserRole role,
            boolean includeLegacyClaim
    ) {
        return signTokenWithRoleValue(
                secret,
                issuer,
                audience,
                expiresAt,
                role == null ? null : role.name(),
                includeLegacyClaim);
    }

    private String signTokenWithRoleValue(
            String secret,
            String issuer,
            String audience,
            Instant expiresAt,
            String roleValue
    ) {
        return signTokenWithRoleValue(secret, issuer, audience, expiresAt, roleValue, false);
    }

    private String signTokenWithRoleValue(
            String secret,
            String issuer,
            String audience,
            Instant expiresAt,
            String roleValue,
            boolean includeLegacyClaim
    ) {
        SecretKey key = new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256");
        JwtEncoder encoder = NimbusJwtEncoder.withSecretKey(key).build();
        JwtClaimsSet.Builder claims = JwtClaimsSet.builder()
                .issuer(issuer)
                .subject(USER_ID.toString())
                .audience(List.of(audience))
                .issuedAt(expiresAt.minusSeconds(300))
                .expiresAt(expiresAt);
        if (roleValue != null) {
            claims.claim(jwtProperties.getRoleClaim(), roleValue);
        }
        if (includeLegacyClaim) {
            // R5.1 §3.7: legacy claim compatibility check only; no code reads this claim.
            claims.claim("tid", UUID.randomUUID().toString());
        }
        JwsHeader header = JwsHeader.with(MacAlgorithm.HS256).build();
        return encoder.encode(JwtEncoderParameters.from(header, claims.build())).getTokenValue();
    }

    private static DocumentContext assertErrorEnvelope(MvcResult result, String expectedCode) throws Exception {
        String body = result.getResponse().getContentAsString();
        DocumentContext json = JsonPath.parse(body);
        Map<String, Object> root = json.read("$");
        assertThat(root.keySet()).containsExactly("error");
        assertThat((String) json.read("$.error.code")).isEqualTo(expectedCode);
        assertThat((String) json.read("$.error.message")).isNotBlank();
        String traceId = json.read("$.error.traceId");
        assertThat(traceId).isNotBlank();
        assertThat(traceId).isEqualTo(result.getResponse().getHeader("X-Trace-Id"));
        return json;
    }

    @TestConfiguration(proxyBeanMethods = false)
    static class SecurityProbeConfiguration {

        @Bean
        SecurityProbeController securityProbeController() {
            return new SecurityProbeController();
        }

        @Bean
        AdminProbeController adminProbeController() {
            return new AdminProbeController();
        }
    }

    @RestController
    @RequestMapping("/api/v1/probe/secure")
    static class SecurityProbeController {

        @GetMapping("/me")
        ApiResponse<Map<String, Object>> me() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("userId", CurrentUser.requireUserId().toString());
            var authentication = SecurityContextHolder.getContext().getAuthentication();
            data.put("principalName", authentication == null ? null : authentication.getName());
            // Spring Security 7.2 adds an internal FACTOR_BEARER authority; expose only role authorities.
            data.put("authorities", authentication == null
                    ? List.of()
                    : authentication.getAuthorities().stream()
                    .map(GrantedAuthority::getAuthority)
                    .filter(value -> value.startsWith(RoleAuthority.PREFIX))
                    .toList());
            return ApiResponse.ok(data);
        }
    }

    /** Test-only probe for the ADMIN rule; no production endpoint is added. */
    @RestController
    @RequestMapping("/api/v1/admin")
    static class AdminProbeController {

        @GetMapping("/probe/students")
        ApiResponse<Map<String, Object>> students() {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("userId", CurrentUser.requireUserId().toString());
            data.put("role", CurrentUser.requireAdmin().name());
            return ApiResponse.ok(data);
        }
    }
}
