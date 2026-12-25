package com.ielts.platform.business.writing.domain;

/**
 * Error codes for the writing-review slice. The public contract reuses the framework-level
 * {@code VALIDATION_ERROR} and {@code NOT_FOUND} codes; no writing-specific code is introduced.
 */
public final class WritingErrorCodes {

    public static final String NOT_FOUND = "NOT_FOUND";

    public static final String MESSAGE_NOT_FOUND = "The writing review does not exist.";

    private WritingErrorCodes() {
    }
}
