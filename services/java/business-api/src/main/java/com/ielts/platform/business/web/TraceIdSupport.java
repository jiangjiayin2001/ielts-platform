package com.ielts.platform.business.web;

import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;

/**
 * Resolves the trace identifier for response envelopes without altering TraceIdFilter semantics.
 * Never throws: missing context degrades to an empty string.
 */
final class TraceIdSupport {

    private static final String MDC_TRACE_ID = "trace_id";
    private static final String TRACE_ATTRIBUTE = TraceIdFilter.class.getName() + ".traceId";

    private TraceIdSupport() {
    }

    static String fromMdc() {
        String traceId = MDC.get(MDC_TRACE_ID);
        return traceId == null || traceId.isBlank() ? "" : traceId;
    }

    static String currentTraceId(HttpServletRequest request) {
        String traceId = fromMdc();
        if (!traceId.isEmpty()) {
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
