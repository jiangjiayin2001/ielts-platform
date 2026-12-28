package com.ielts.platform.business.writing.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Writing-review failure mapped by {@code WritingReviewExceptionHandler}. A review that does not
 * exist (including one owned by another learner) is reported as 404 NOT_FOUND without leaking its
 * existence; field validation reuses the shared {@code AuthException} + global handler.
 */
public final class WritingException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private WritingException(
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

    public static WritingException notFound() {
        return new WritingException(
                HttpStatus.NOT_FOUND,
                WritingErrorCodes.NOT_FOUND,
                WritingErrorCodes.MESSAGE_NOT_FOUND,
                List.of());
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
