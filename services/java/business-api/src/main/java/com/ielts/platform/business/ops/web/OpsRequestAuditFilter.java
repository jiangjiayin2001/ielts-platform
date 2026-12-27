package com.ielts.platform.business.ops.web;

import com.ielts.platform.business.identity.api.ClientAddress;
import com.ielts.platform.business.ops.config.OpsMonitorProperties;
import com.ielts.platform.business.ops.domain.OpsEventDraft;
import com.ielts.platform.business.ops.domain.OpsEventLevel;
import com.ielts.platform.business.ops.domain.OpsEventType;
import com.ielts.platform.business.ops.domain.OpsPaths;
import com.ielts.platform.business.ops.service.OpsEventSink;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.core.annotation.Order;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.oauth2.server.resource.authentication.JwtAuthenticationToken;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.ObjectMapper;

import java.io.IOException;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.UUID;

/**
 * Records one operations event per monitored business-api request.
 *
 * <p>Order 0 places this filter after the Spring Security chain (order -100) and before the
 * controller, so the authenticated principal is available and the final response status is
 * known. The event is built in {@code finally}, so failed and rejected requests are recorded
 * too. Only metadata is captured: never the request/response body, the Authorization header,
 * the query string, passwords or e-mail addresses.
 */
@Component
@Order(0)
public class OpsRequestAuditFilter extends OncePerRequestFilter {

    private static final String SOURCE = "business-api";
    private static final String USER_AGENT_HEADER = "User-Agent";
    private static final int MAX_USER_AGENT_LENGTH = 200;
    private static final String ROLE_CLAIM = "role";
    private static final String TRACE_ID_MDC_KEY = "trace_id";
    private static final String READ_METHOD = "GET";
    /** 上传素材的只读访问（音频/图片/PDF）：每条请求都写事件会把事件表刷爆，必须跳过。 */
    private static final String SKIPPED_MEDIA_PREFIX = "/media/";

    private final OpsMonitorProperties properties;
    private final OpsEventSink sink;
    private final ObjectMapper objectMapper;

    public OpsRequestAuditFilter(
            OpsMonitorProperties properties,
            OpsEventSink sink,
            ObjectMapper objectMapper
    ) {
        this.properties = properties;
        this.sink = sink;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        String rawPath = request.getRequestURI();
        if (!properties.isEnabled()
                || rawPath.startsWith(SKIPPED_MEDIA_PREFIX)
                || !OpsPaths.isMonitorable(rawPath)) {
            filterChain.doFilter(request, response);
            return;
        }
        long startedAt = System.nanoTime();
        try {
            filterChain.doFilter(request, response);
        } finally {
            recordEvent(request, response, rawPath, startedAt);
        }
    }

    private void recordEvent(
            HttpServletRequest request,
            HttpServletResponse response,
            String rawPath,
            long startedAt
    ) {
        int status = response.getStatus();
        int durationMs = (int) Math.max(0L, (System.nanoTime() - startedAt) / 1_000_000L);
        boolean slow = durationMs >= properties.getSlowThresholdMs();
        String method = request.getMethod();

        OpsEventType type;
        OpsEventLevel level;
        if (status >= 500) {
            type = OpsEventType.HTTP_SERVER_ERROR;
            level = OpsEventLevel.ERROR;
        } else if (status >= 400) {
            type = OpsEventType.HTTP_CLIENT_ERROR;
            level = OpsEventLevel.WARN;
        } else if (slow) {
            type = OpsEventType.HTTP_SLOW;
            level = OpsEventLevel.WARN;
        } else {
            type = OpsEventType.HTTP_REQUEST;
            level = OpsEventLevel.INFO;
        }

        boolean successfulRead = READ_METHOD.equalsIgnoreCase(method)
                && status >= 200 && status < 300;
        if (!properties.isIncludeSuccessfulReads() && successfulRead && !slow) {
            return;
        }

        String normalizedPath = OpsPaths.normalize(rawPath);
        String clientIp = ClientAddress.resolve(request);
        Actor actor = resolveActor();
        String message = "%s %s %d %dms".formatted(method, normalizedPath, status, durationMs);
        String detailJson = buildDetailJson(request, clientIp, status);
        sink.record(new OpsEventDraft(
                type,
                level,
                SOURCE,
                actor.userId(),
                actor.role(),
                method,
                normalizedPath,
                status,
                durationMs,
                MDC.get(TRACE_ID_MDC_KEY),
                clientIp,
                message,
                detailJson));
    }

    private String buildDetailJson(HttpServletRequest request, String clientIp, int status) {
        String userAgent = request.getHeader(USER_AGENT_HEADER);
        if (userAgent == null) {
            userAgent = "";
        } else if (userAgent.length() > MAX_USER_AGENT_LENGTH) {
            userAgent = userAgent.substring(0, MAX_USER_AGENT_LENGTH);
        }
        Map<String, String> detail = new LinkedHashMap<>();
        detail.put("clientIp", clientIp);
        detail.put("userAgent", userAgent);
        detail.put("statusFamily", (status / 100) + "xx");
        try {
            return objectMapper.writeValueAsString(detail);
        } catch (JacksonException ex) {
            return null;
        }
    }

    private static Actor resolveActor() {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication instanceof JwtAuthenticationToken token) {
            UUID userId = parseUserId(token.getToken().getSubject());
            String role = token.getToken().getClaimAsString(ROLE_CLAIM);
            return new Actor(userId, role);
        }
        return new Actor(null, null);
    }

    private static UUID parseUserId(String subject) {
        if (subject == null || subject.isBlank()) {
            return null;
        }
        try {
            return UUID.fromString(subject);
        } catch (IllegalArgumentException ex) {
            return null;
        }
    }

    private record Actor(UUID userId, String role) {
    }
}
