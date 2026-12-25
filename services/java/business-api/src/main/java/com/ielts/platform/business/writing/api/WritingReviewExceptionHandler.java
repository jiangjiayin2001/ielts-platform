package com.ielts.platform.business.writing.api;

import com.ielts.platform.business.web.ApiError;
import com.ielts.platform.business.web.ApiErrorEnvelope;
import com.ielts.platform.business.web.TraceIdFilter;
import com.ielts.platform.business.writing.domain.WritingException;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/**
 * Maps writing-review failures ({@link WritingException}) to the shared error envelope. Field
 * validation reuses the shared {@code AuthException} handler and role failures reuse the
 * security handlers.
 *
 * <p>Ordered ahead of the global advice, whose catch-all {@code Exception} handler would otherwise
 * turn a 404 NOT_FOUND into a 500 INTERNAL_ERROR.
 */
@RestControllerAdvice
@Order(Ordered.HIGHEST_PRECEDENCE)
public class WritingReviewExceptionHandler {

    @ExceptionHandler(WritingException.class)
    public ResponseEntity<ApiErrorEnvelope> handleWritingException(
            WritingException ex,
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
