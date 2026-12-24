package com.ielts.platform.business.identity.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Business authentication failure carrying only a frozen contract error code and a
 * user-facing message. Never carries secrets, tokens, SQL, or internal class names.
 */
public final class AuthException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;
    private final int retryAfterSeconds;

    private AuthException(
            HttpStatus status,
            String code,
            String message,
            List<ApiError.FieldViolation> details,
            int retryAfterSeconds
    ) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
        this.retryAfterSeconds = retryAfterSeconds;
    }

    public static AuthException of(HttpStatus status, String code, String message) {
        return new AuthException(status, code, message, List.of(), 0);
    }

    public static AuthException validation(String field, String reason) {
        return new AuthException(
                HttpStatus.BAD_REQUEST,
                AuthErrorCodes.VALIDATION_ERROR,
                "The request is invalid.",
                List.of(new ApiError.FieldViolation(field, reason)),
                0
        );
    }

    public static AuthException rateLimited(int retryAfterSeconds) {
        return new AuthException(
                HttpStatus.TOO_MANY_REQUESTS,
                AuthErrorCodes.RATE_LIMITED,
                "Too many requests. Please try again later.",
                List.of(),
                Math.max(1, retryAfterSeconds)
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

    public int retryAfterSeconds() {
        return retryAfterSeconds;
    }
}
