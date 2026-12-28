package com.ielts.platform.business.vocabulary.api;

import com.ielts.platform.business.vocabulary.domain.VocabularyException;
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
 * Maps vocabulary-specific codes (VOCAB_*) raised as {@link VocabularyException}. Field validation
 * reuses the shared {@code AuthException} handler and role failures reuse the security handlers.
 */
@RestControllerAdvice
public class VocabularyExceptionHandler {

    @ExceptionHandler(VocabularyException.class)
    public ResponseEntity<ApiErrorEnvelope> handleVocabularyException(
            VocabularyException ex,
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
