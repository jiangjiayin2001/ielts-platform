package com.ielts.platform.business.identity.api;

import com.ielts.platform.business.identity.domain.AuthException;
import com.ielts.platform.business.web.ApiError;
import com.ielts.platform.business.web.ApiErrorEnvelope;
import com.ielts.platform.business.web.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;

/** Maps business authentication failures to the frozen nested error envelope. */
@Order(Ordered.HIGHEST_PRECEDENCE)
@RestControllerAdvice
public class AuthExceptionHandler {

    @ExceptionHandler(AuthException.class)
    public ResponseEntity<ApiErrorEnvelope> handleAuthException(AuthException ex, HttpServletRequest request) {
        ApiError error = new ApiError(
                ex.code(),
                ex.getMessage(),
                ex.details(),
                resolveTraceId(request)
        );
        ResponseEntity.BodyBuilder builder = ResponseEntity.status(ex.status())
                .header(HttpHeaders.CACHE_CONTROL, "no-store");
        if (ex.status() == HttpStatus.UNAUTHORIZED) {
            builder.header(HttpHeaders.WWW_AUTHENTICATE, "Bearer");
        }
        if (ex.retryAfterSeconds() > 0) {
            builder.header(HttpHeaders.RETRY_AFTER, Integer.toString(ex.retryAfterSeconds()));
        }
        return builder.body(new ApiErrorEnvelope(error));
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
