package com.ielts.platform.business.web;

import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.core.env.Environment;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

@Component
@Order(Ordered.HIGHEST_PRECEDENCE)
public class TraceIdFilter extends OncePerRequestFilter {

    public static final String HEADER_NAME = "X-Request-Id";
    public static final String TRACE_HEADER_NAME = "X-Trace-Id";

    private static final Logger LOGGER = LoggerFactory.getLogger(TraceIdFilter.class);
    private static final String ATTRIBUTE_NAME = TraceIdFilter.class.getName() + ".requestId";
    private static final String TRACE_ATTRIBUTE_NAME = TraceIdFilter.class.getName() + ".traceId";
    private static final Pattern VALID_REQUEST_ID = Pattern.compile("^[A-Za-z0-9._:-]{1,128}$");
    private static final Pattern VALID_TRACE_ID = Pattern.compile("^[A-Fa-f0-9]{16}([A-Fa-f0-9]{16})?$");

    private final String environment;

    public TraceIdFilter(Environment environment) {
        this.environment = environment.getProperty("app.environment", "development");
    }

    @Override
    protected void doFilterInternal(
            HttpServletRequest request,
            HttpServletResponse response,
            FilterChain filterChain
    ) throws ServletException, IOException {
        long startedAt = System.nanoTime();
        String requestId = resolveRequestId(request.getHeader(HEADER_NAME));
        String traceId = resolveTraceId(request.getHeader(TRACE_HEADER_NAME));

        request.setAttribute(ATTRIBUTE_NAME, requestId);
        request.setAttribute(TRACE_ATTRIBUTE_NAME, traceId);
        response.setHeader(HEADER_NAME, requestId);
        response.setHeader(TRACE_HEADER_NAME, traceId);



        MDC.put("request_id", requestId);
        MDC.put("trace_id", traceId);
        MDC.put("method", request.getMethod());
        MDC.put("path", request.getRequestURI());

        try {
            filterChain.doFilter(request, response);
        }
        finally {
            long durationMs = (System.nanoTime() - startedAt) / 1_000_000;
            MDC.put("status", Integer.toString(response.getStatus()));
            MDC.put("duration_ms", Long.toString(durationMs));
            if (response.getStatus() >= 500) {
                MDC.put("error_code", "HTTP_5XX");
            }
            else if (response.getStatus() >= 400) {
                MDC.put("error_code", "HTTP_4XX");
            }
            LOGGER.info("http_request");


            MDC.remove("request_id");
            MDC.remove("trace_id");
            MDC.remove("method");
            MDC.remove("path");
            MDC.remove("status");
            MDC.remove("duration_ms");
            MDC.remove("error_code");
        }
    }

    public static String getRequestId(HttpServletRequest request) {
        Object requestId = request.getAttribute(ATTRIBUTE_NAME);
        if (requestId instanceof String value) {
            return value;
        }
        throw new IllegalStateException("Request ID context is unavailable");
    }

    private static String resolveRequestId(String candidate) {
        if (candidate != null && VALID_REQUEST_ID.matcher(candidate).matches()) {
            return candidate;
        }
        return UUID.randomUUID().toString();
    }

    private static String resolveTraceId(String candidate) {
        if (candidate != null && VALID_TRACE_ID.matcher(candidate).matches()) {
            return candidate.toLowerCase();
        }
        return UUID.randomUUID().toString().replace("-", "");
    }
}