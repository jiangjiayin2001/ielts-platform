package com.ielts.platform.business.admin.domain;

import com.ielts.platform.business.admin.dto.AdminErrorCodes;
import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Admin-management failure mapped by {@code AdminExceptionHandler}: only the two admin-specific
 * codes (STUDENT_NOT_FOUND, EXPORT_TOO_LARGE). Generic validation/authorization failures reuse
 * the shared {@code AuthException} + global handler.
 */
public final class AdminException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private AdminException(HttpStatus status, String code, String message, List<ApiError.FieldViolation> details) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static AdminException studentNotFound() {
        return new AdminException(
                HttpStatus.NOT_FOUND,
                AdminErrorCodes.STUDENT_NOT_FOUND,
                AdminErrorCodes.MESSAGE_STUDENT_NOT_FOUND,
                List.of()
        );
    }

    public static AdminException exportTooLarge() {
        return new AdminException(
                HttpStatus.BAD_REQUEST,
                AdminErrorCodes.EXPORT_TOO_LARGE,
                AdminErrorCodes.MESSAGE_EXPORT_TOO_LARGE,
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
