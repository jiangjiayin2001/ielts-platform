package com.ielts.platform.business.asset.api;

import com.ielts.platform.business.asset.domain.AssetException;
import com.ielts.platform.business.web.ApiError;
import com.ielts.platform.business.web.ApiErrorEnvelope;
import com.ielts.platform.business.web.TraceIdFilter;
import jakarta.servlet.http.HttpServletRequest;
import org.slf4j.MDC;
import org.springframework.http.HttpHeaders;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.ExceptionHandler;
import org.springframework.web.bind.annotation.RestControllerAdvice;
import org.springframework.web.multipart.MaxUploadSizeExceededException;

/**
 * Maps asset failures raised as {@link AssetException} (ASSET_TYPE_NOT_ALLOWED,
 * ASSET_TOO_LARGE, ASSET_NOT_FOUND) and the container-level multipart size overflow to the
 * unified error envelope. Generic field validation reuses the shared {@code AuthException} +
 * global handler.
 */
@RestControllerAdvice
public class AssetExceptionHandler {

    @ExceptionHandler(AssetException.class)
    public ResponseEntity<ApiErrorEnvelope> handleAssetException(
            AssetException ex,
            HttpServletRequest request
    ) {
        return build(ex.status().value(), ex.code(), ex.getMessage(), ex.details(), request);
    }

    @ExceptionHandler(MaxUploadSizeExceededException.class)
    public ResponseEntity<ApiErrorEnvelope> handleMaxUploadSize(
            MaxUploadSizeExceededException ex,
            HttpServletRequest request
    ) {
        AssetException tooLarge = AssetException.tooLarge();
        return build(tooLarge.status().value(), tooLarge.code(), tooLarge.getMessage(), tooLarge.details(), request);
    }

    private static ResponseEntity<ApiErrorEnvelope> build(
            int status,
            String code,
            String message,
            java.util.List<ApiError.FieldViolation> details,
            HttpServletRequest request
    ) {
        ApiError error = new ApiError(code, message, details, resolveTraceId(request));
        return ResponseEntity.status(status)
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
