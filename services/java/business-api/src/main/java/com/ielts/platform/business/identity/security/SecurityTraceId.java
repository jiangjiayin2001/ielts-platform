package com.ielts.platform.business.identity.security;

import com.ielts.platform.business.web.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;

/**
 * Resolves the trace identifier for security error envelopes. Mirrors the T03 fallback order
 * (MDC {@code trace_id} first, then the request attribute written by {@link TraceIdFilter}) without
 * modifying T03 code. Never throws; missing context degrades to an empty string.
 */
final class SecurityTraceId {

    private static final String MDC_TRACE_ID = "trace_id";
    private static final String TRACE_ATTRIBUTE = TraceIdFilter.class.getName() + ".traceId";

    private SecurityTraceId() {
    }

    static String current(HttpServletRequest request) {
        String traceId = MDC.get(MDC_TRACE_ID);
        if (traceId != null && !traceId.isBlank()) {
            return traceId;
        }
        if (request != null) {
            Object attribute = request.getAttribute(TRACE_ATTRIBUTE);
            if (attribute instanceof String value && !value.isBlank()) {
                return value;
            }
        }
        return "";
    }
}
