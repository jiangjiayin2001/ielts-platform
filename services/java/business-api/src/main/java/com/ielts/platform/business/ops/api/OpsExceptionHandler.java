package com.ielts.platform.business.ops.api;

import com.ielts.platform.business.ops.domain.OpsException;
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
 * Maps operations-console failures raised as {@link OpsException} (OPS_INVALID_FILTER,
 * OPS_INVALID_WINDOW, OPS_INVALID_RETENTION, OPS_EVENT_NOT_FOUND) to the unified nested error
 * envelope with Cache-Control no-store.
 */
@RestControllerAdvice
public class OpsExceptionHandler {

    @ExceptionHandler(OpsException.class)
    public ResponseEntity<ApiErrorEnvelope> handleOpsException(
            OpsException ex,
            HttpServletRequest request
    ) {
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
