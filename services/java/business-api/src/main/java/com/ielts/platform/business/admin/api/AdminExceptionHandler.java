package com.ielts.platform.business.admin.api;

import com.ielts.platform.business.admin.domain.AdminException;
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
 * Maps admin-management error codes (STUDENT_NOT_FOUND, EXPORT_TOO_LARGE,
 * STUDENT_STATUS_CONFLICT) raised as {@link AdminException}. Validation errors and self-target
 * FORBIDDEN reuse the shared {@code AuthException} + global handlers instead of duplicating
 * their mapping here.
 */
@RestControllerAdvice
public class AdminExceptionHandler {

    @ExceptionHandler(AdminException.class)
    public ResponseEntity<ApiErrorEnvelope> handleAdminException(AdminException ex, HttpServletRequest request) {
        ApiError error = new ApiError(
                ex.code(),
                ex.getMessage(),
                ex.details(),
                resolveTraceId(request)
        );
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
