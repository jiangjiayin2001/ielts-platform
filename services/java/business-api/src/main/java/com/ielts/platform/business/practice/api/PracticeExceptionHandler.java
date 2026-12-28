package com.ielts.platform.business.practice.api;

import com.ielts.platform.business.practice.domain.PracticeException;
import com.ielts.platform.business.web.ApiError;
import com.ielts.platform.business.web.ApiErrorEnvelope;
import com.ielts.platform.business.web.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps practice-specific codes (PRACTICE_*) raised as {@link PracticeException}. Field validation
 * reuses the shared {@code AuthException} handler and role failures reuse the security handlers.
 */
@RestControllerAdvice
public class PracticeExceptionHandler {

    @ExceptionHandler(PracticeException.class)
    public ResponseEntity<ApiErrorEnvelope> handlePracticeException(
            PracticeException ex,
            HttpServletRequest request
    ) {
        ApiError error = new ApiError(ex.code(), ex.getMessage(), ex.details(), resolveTraceId(request));
        return ResponseEntity.status(ex.status())
                .header(HttpHeaders.CACHE_CONTROL, "no-store")
                .body(new ApiErrorEnvelope(error));
    }

    private static String resolveTraceId(HttpServletRequest request) {
        String fromMdc = MDC.get("trace_id");
        if (fromMdc != null && !fromMdc.isBlank()) {
            return fromMdc;
        }
        Object attribute = request.getAttribute(TraceIdFilter.class.getName() + ".traceId");
        return attribute instanceof String value && !value.isBlank() ? value : "";
    }
}
