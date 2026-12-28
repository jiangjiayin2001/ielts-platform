package com.ielts.platform.business.practice.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Practice-slice failure mapped by {@code PracticeExceptionHandler}. Only practice-specific codes
 * live here; field validation reuses the shared {@code AuthException} + global handler, and
 * role/authorization failures reuse the shared security handlers.
 */
public final class PracticeException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private PracticeException(HttpStatus status, String code, String message, List<ApiError.FieldViolation> details) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static PracticeException questionSetNotFound() {
        return new PracticeException(HttpStatus.NOT_FOUND,
                PracticeErrorCodes.QUESTION_SET_NOT_FOUND,
                PracticeErrorCodes.MESSAGE_QUESTION_SET_NOT_FOUND, List.of());
    }

    public static PracticeException paperNotFound() {
        return new PracticeException(HttpStatus.NOT_FOUND,
                PracticeErrorCodes.PAPER_NOT_FOUND,
                PracticeErrorCodes.MESSAGE_PAPER_NOT_FOUND, List.of());
    }

    /** Also used for a session owned by another learner: cross-user access is reported as 404. */
    public static PracticeException sessionNotFound() {
        return new PracticeException(HttpStatus.NOT_FOUND,
                PracticeErrorCodes.SESSION_NOT_FOUND,
                PracticeErrorCodes.MESSAGE_SESSION_NOT_FOUND, List.of());
    }

    public static PracticeException sessionAlreadySubmitted() {
        return new PracticeException(HttpStatus.CONFLICT,
                PracticeErrorCodes.SESSION_ALREADY_SUBMITTED,
                PracticeErrorCodes.MESSAGE_SESSION_ALREADY_SUBMITTED, List.of());
    }

    /** Reading the result of an attempt that is still in progress. */
    public static PracticeException sessionNotSubmitted() {
        return new PracticeException(HttpStatus.CONFLICT,
                PracticeErrorCodes.SESSION_NOT_SUBMITTED,
                PracticeErrorCodes.MESSAGE_SESSION_NOT_SUBMITTED, List.of());
    }

    public static PracticeException dataCorrupt() {
        return new PracticeException(HttpStatus.INTERNAL_SERVER_ERROR,
                PracticeErrorCodes.DATA_CORRUPT,
                PracticeErrorCodes.MESSAGE_DATA_CORRUPT, List.of());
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
