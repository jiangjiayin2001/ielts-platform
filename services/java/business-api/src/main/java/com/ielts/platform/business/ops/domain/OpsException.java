package com.ielts.platform.business.ops.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Operations-console failures mapped by {@code OpsExceptionHandler} to the unified error
 * envelope. Covers the four OPS_* codes only; authentication/authorization failures stay with
 * the shared security handlers.
 */
public final class OpsException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private OpsException(
            HttpStatus status,
            String code,
            String message,
            List<ApiError.FieldViolation> details
    ) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static OpsException invalidFilter(String message) {
        return new OpsException(
                HttpStatus.BAD_REQUEST,
                OpsErrorCodes.OPS_INVALID_FILTER,
                message == null || message.isBlank()
                        ? OpsErrorCodes.MESSAGE_OPS_INVALID_FILTER
                        : message,
                List.of()
        );
    }

    public static OpsException invalidWindow(String message) {
        return new OpsException(
                HttpStatus.BAD_REQUEST,
                OpsErrorCodes.OPS_INVALID_WINDOW,
                message == null || message.isBlank()
                        ? OpsErrorCodes.MESSAGE_OPS_INVALID_WINDOW
                        : message,
                List.of()
        );
    }

    public static OpsException invalidRetention(String message) {
        return new OpsException(
                HttpStatus.BAD_REQUEST,
                OpsErrorCodes.OPS_INVALID_RETENTION,
                message == null || message.isBlank()
                        ? OpsErrorCodes.MESSAGE_OPS_INVALID_RETENTION
                        : message,
                List.of()
        );
    }

    public static OpsException eventNotFound() {
        return new OpsException(
                HttpStatus.NOT_FOUND,
                OpsErrorCodes.OPS_EVENT_NOT_FOUND,
                OpsErrorCodes.MESSAGE_OPS_EVENT_NOT_FOUND,
                List.of()
        );
    }

    public static OpsException auditNotFound() {
        return new OpsException(
                HttpStatus.NOT_FOUND,
                OpsErrorCodes.OPS_AUDIT_NOT_FOUND,
                OpsErrorCodes.MESSAGE_OPS_AUDIT_NOT_FOUND,
                List.of()
        );
    }

    public HttpStatus status() {
        return status;
    }

    public String code() {
        return code;
    }

    public List<ApiError.FieldViolation> details() {
        return details;
    }
}
