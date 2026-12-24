package com.ielts.platform.business.vocabulary.domain;

import com.ielts.platform.business.web.ApiError;
import org.springframework.http.HttpStatus;

import java.util.List;

/**
 * Vocabulary-slice failure mapped by {@code VocabularyExceptionHandler}. Field validation reuses
 * the shared {@code AuthException} + global handler and role failures reuse the security handlers.
 */
public final class VocabularyException extends RuntimeException {

    private final HttpStatus status;
    private final String code;
    private final List<ApiError.FieldViolation> details;

    private VocabularyException(HttpStatus status, String code, String message, List<ApiError.FieldViolation> details) {
        super(message, null, false, false);
        this.status = status;
        this.code = code;
        this.details = details == null ? List.of() : List.copyOf(details);
    }

    public static VocabularyException wordNotFound() {
        return new VocabularyException(HttpStatus.NOT_FOUND,
                VocabularyErrorCodes.WORD_NOT_FOUND,
                VocabularyErrorCodes.MESSAGE_WORD_NOT_FOUND, List.of());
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
