package com.ielts.platform.business.ops.web;

import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.domain.OpsEventDraft;
import com.ielts.platform.business.ops.domain.OpsEventLevel;
import com.ielts.platform.business.ops.domain.OpsEventType;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.DisplayName;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.jwt.Jwt;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import tools.jackson.databind.json.JsonMapper;

import java.util.List;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;

import static org.assertj.core.api.Assertions.assertThat;

/**
 * Filter rules of T50: classification order, level mapping, ops/health exclusion, optional
 * successful-read skipping and the sensitive-data boundary.
 */
class OpsRequestAuditFilterTest {

    @AfterEach
    void clearContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    @DisplayName("a 200 request is recorded as HTTP_REQUEST / INFO with the normalised path")
    void recordsInfoEventForSuccessfulRequest() throws Exception {
        OpsEventDraft draft = runRequest(new OpsMonitorProperties(), "GET", "/api/v1/papers", 200);

        assertThat(draft).isNotNull();
        assertThat(draft.type()).isEqualTo(OpsEventType.HTTP_REQUEST);
        assertThat(draft.level()).isEqualTo(OpsEventLevel.INFO);
        assertThat(draft.source()).isEqualTo("business-api");
        assertThat(draft.httpMethod()).isEqualTo("GET");
        assertThat(draft.httpPath()).isEqualTo("/api/v1/papers");
        assertThat(draft.httpStatus()).isEqualTo(200);
        assertThat(draft.durationMs()).isNotNegative();
        assertThat(draft.message()).startsWith("GET /api/v1/papers 200 ");
    }

    @Test
    @DisplayName("a 500 response is recorded as HTTP_SERVER_ERROR / ERROR")
    void recordsErrorEventForServerError() throws Exception {
        OpsEventDraft draft = runRequest(new OpsMonitorProperties(), "POST", "/api/v1/papers", 500);

        assertThat(draft).isNotNull();
        assertThat(draft.type()).isEqualTo(OpsEventType.HTTP_SERVER_ERROR);
        assertThat(draft.level()).isEqualTo(OpsEventLevel.ERROR);
        assertThat(draft.httpStatus()).isEqualTo(500);
    }

    @Test
    @DisplayName("a 404 response is recorded as HTTP_CLIENT_ERROR / WARN")
    void recordsWarnEventForClientError() throws Exception {
        OpsEventDraft draft = runRequest(new OpsMonitorProperties(), "GET", "/api/v1/papers", 404);

        assertThat(draft).isNotNull();
        assertThat(draft.type()).isEqualTo(OpsEventType.HTTP_CLIENT_ERROR);
        assertThat(draft.level()).isEqualTo(OpsEventLevel.WARN);
        assertThat(draft.httpStatus()).isEqualTo(404);
    }

    @Test
    @DisplayName("a 200 response at or above the slow threshold is HTTP_SLOW / WARN")
    void recordsWarnEventForSlowSuccessfulRequest() throws Exception {
        OpsMonitorProperties properties = new OpsMonitorProperties();
        properties.setSlowThresholdMs(0);

        OpsEventDraft draft = runRequest(properties, "GET", "/api/v1/papers", 200);

        assertThat(draft).isNotNull();
        assertThat(draft.type()).isEqualTo(OpsEventType.HTTP_SLOW);
        assertThat(draft.level()).isEqualTo(OpsEventLevel.WARN);
    }

    @Test
    @DisplayName("requests to the operations endpoints themselves are never recorded")
    void doesNotRecordOpsEndpoints() throws Exception {
        OpsEventDraft draft = runRequest(new OpsMonitorProperties(), "GET", "/api/v1/ops/events", 200);

        assertThat(draft).isNull();
    }

    @Test
    @DisplayName("with includeSuccessfulReads=false a GET 200 is skipped while a POST 200 is kept")
    void skipsSuccessfulReadsWhenConfigured() throws Exception {
        OpsMonitorProperties properties = new OpsMonitorProperties();
        properties.setIncludeSuccessfulReads(false);

        assertThat(runRequest(properties, "GET", "/api/v1/papers", 200)).isNull();

        OpsEventDraft writeDraft = runRequest(properties, "POST", "/api/v1/papers", 200);
        assertThat(writeDraft).isNotNull();
        assertThat(writeDraft.type()).isEqualTo(OpsEventType.HTTP_REQUEST);
        assertThat(writeDraft.level()).isEqualTo(OpsEventLevel.INFO);
    }

    @Test
    @DisplayName("captures the JWT actor and metadata detail but never the token or query string")
    void capturesActorAndDetailWithoutSensitiveData() throws Exception {
        UUID userId = UUID.fromString("0f8fad5b-d9cb-469f-a165-70867728950e");
        Jwt jwt = Jwt.withTokenValue("secret-token-value")
                .header("alg", "HS256")
                .claim("sub", userId.toString())
                .claim("role", "OPS")
                .build();
        SecurityContextHolder.getContext()
                .setAuthentication(new JwtAuthenticationToken(jwt, List.of()));

        AtomicReference<OpsEventDraft> captured = new AtomicReference<>();
        OpsRequestAuditFilter filter = new OpsRequestAuditFilter(
                new OpsMonitorProperties(), captured::set, JsonMapper.builder().build());
        MockHttpServletRequest request = new MockHttpServletRequest(
                "GET", "/api/v1/papers/fa21fb43-c71b-4045-9372-99852e133933");
        request.addHeader("Authorization", "Bearer secret-token-value");
        request.addHeader("User-Agent", "JUnitBrowser/1.0");
        request.setRemoteAddr("203.0.113.7");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response,
                (servletRequest, servletResponse) ->
                        ((HttpServletResponse) servletResponse).setStatus(200));

        OpsEventDraft draft = captured.get();
        assertThat(draft).isNotNull();
        assertThat(draft.actorUserId()).isEqualTo(userId);
        assertThat(draft.actorRole()).isEqualTo("OPS");
        assertThat(draft.httpPath()).isEqualTo("/api/v1/papers/{id}");
        assertThat(draft.clientIp()).isEqualTo("203.0.113.7");
        assertThat(draft.detailJson())
                .contains("\"clientIp\":\"203.0.113.7\"")
                .contains("\"userAgent\":\"JUnitBrowser/1.0\"")
                .contains("\"statusFamily\":\"2xx\"")
                .doesNotContain("secret-token-value");
    }

    private static OpsEventDraft runRequest(
            OpsMonitorProperties properties,
            String method,
            String path,
            int status
    ) throws Exception {
        AtomicReference<OpsEventDraft> captured = new AtomicReference<>();
        OpsRequestAuditFilter filter = new OpsRequestAuditFilter(
                properties, captured::set, JsonMapper.builder().build());
        MockHttpServletRequest request = new MockHttpServletRequest(method, path);
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(request, response,
                (servletRequest, servletResponse) ->
                        ((HttpServletResponse) servletResponse).setStatus(status));

        return captured.get();
    }
}
